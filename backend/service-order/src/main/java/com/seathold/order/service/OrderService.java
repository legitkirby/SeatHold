
package com.seathold.order.service;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.Tracer;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.seathold.common.BusinessException;
import com.seathold.common.ErrorCode;
import com.seathold.common.Result;
import com.seathold.order.client.EventClient;
import com.seathold.order.client.EventQueryClient;
import com.seathold.order.client.PaymentClient;
import com.seathold.order.client.UserClient;
import com.seathold.order.config.OrderProperties;
import com.seathold.order.config.SentinelConfig;
import com.seathold.order.dto.*;
import com.seathold.order.entity.Order;
import com.seathold.order.entity.OrderItem;
import com.seathold.order.entity.Ticket;
import com.seathold.order.mapper.OrderItemMapper;
import com.seathold.order.mapper.OrderMapper;
import com.seathold.order.mapper.TicketMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class OrderService {

    private static final Logger log =
            LoggerFactory.getLogger(OrderService.class);

    private final OrderMapper orderMapper;
    private final OrderItemMapper itemMapper;
    private final TicketMapper ticketMapper;
    private final UserClient userClient;
    private final EventClient eventClient;
    private final EventQueryClient eventQueryClient;
    private final PaymentClient paymentClient;
    private final OrderProperties props;

    public OrderService(
            OrderMapper orderMapper,
            OrderItemMapper itemMapper,
            TicketMapper ticketMapper,
            UserClient userClient,
            EventClient eventClient,
            EventQueryClient eventQueryClient,
            PaymentClient paymentClient,
            OrderProperties props) {

        this.orderMapper = orderMapper;
        this.itemMapper = itemMapper;
        this.ticketMapper = ticketMapper;
        this.userClient = userClient;
        this.eventClient = eventClient;
        this.eventQueryClient = eventQueryClient;
        this.paymentClient = paymentClient;
        this.props = props;
    }

    // =========================================================
    // HOLD SEATS AND CREATE ORDER
    // =========================================================

    public Order hold(Long userId, Long eventId, List<Long> seatIds) {

        UserProfile user = unwrap(userClient.get(userId));

        if (!"ACTIVE".equals(user.status())) {
            throw new BusinessException(
                    ErrorCode.FORBIDDEN,
                    "Account is disabled"
            );
        }

        int max = props.getMaxSeatsPerOrder();

        List<Long> ids = List.copyOf(
                new LinkedHashSet<>(seatIds)
        );

        if (ids.isEmpty()) {
            throw new BusinessException(
                    ErrorCode.TICKET_LIMIT_EXCEEDED,
                    "At least one seat must be selected"
            );
        }

        if (ids.size() > max) {
            throw new BusinessException(
                    ErrorCode.TICKET_LIMIT_EXCEEDED,
                    "At most " + max + " seats per order"
            );
        }

        String orderNo = "ORD"
                + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 16)
                .toUpperCase();

        List<SeatDto> seats = unwrap(
                eventClient.hold(
                        new HoldSeatsRequest(eventId, ids, orderNo)
                )
        );

        try {
            return saveOrder(userId, eventId, orderNo, seats);

        } catch (RuntimeException e) {

            log.error(
                    "Saving order {} failed, releasing seats",
                    orderNo,
                    e
            );

            releaseQuietly(orderNo);
            throw e;
        }
    }

    private Order saveOrder(
            Long userId,
            Long eventId,
            String orderNo,
            List<SeatDto> seats) {

        BigDecimal total = seats.stream()
                .map(SeatDto::price)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Order order = new Order();

        order.setOrderNo(orderNo);
        order.setUserId(userId);
        order.setEventId(eventId);
        order.setTotal(total);
        order.setStatus("HELD");

        order.setDeadline(
                LocalDateTime.now().plusSeconds(
                        props.getHoldSeconds()
                )
        );

        orderMapper.insert(order);

        for (SeatDto seat : seats) {

            OrderItem item = new OrderItem();

            item.setOrderId(order.getId());
            item.setSeatId(seat.id());
            item.setPrice(seat.price());

            itemMapper.insert(item);
        }

        log.info(
                "HOLD order={} user={} event={} seats={}",
                orderNo,
                userId,
                eventId,
                seats.size()
        );

        return order;
    }

    // =========================================================
    // PAYMENT
    // =========================================================

    public Order pay(Long userId, Long orderId) {

        Order order = requireOwn(userId, orderId);

        if ("EXPIRED".equals(order.getStatus())) {
            throw new BusinessException(ErrorCode.ORDER_EXPIRED);
        }

        if (!"HELD".equals(order.getStatus())) {
            throw new BusinessException(
                    ErrorCode.ORDER_STATE_INVALID,
                    "Order is " + order.getStatus()
            );
        }

        if (LocalDateTime.now().isAfter(order.getDeadline())) {
            throw new BusinessException(ErrorCode.ORDER_EXPIRED);
        }

        // 1. Claim the order before processing payment.
        // This prevents two simultaneous requests from charging twice.

        if (orderMapper.transition(
                order.getId(),
                "HELD",
                "PAYING"
        ) == 0) {

            throw new BusinessException(
                    ErrorCode.ORDER_STATE_INVALID,
                    "Order is already being processed"
            );
        }

        // 2. Process payment through Payment Service.

        try {

            callPayment(
                    new PayPaymentRequest(
                            order.getId(),
                            userId,
                            order.getTotal()
                    )
            );

        } catch (BusinessException e) {

            // An explicit business rejection or service rejection.
            // Restore HELD so the user can retry.

            orderMapper.transition(
                    order.getId(),
                    "PAYING",
                    "HELD"
            );

            throw e;

        } catch (RuntimeException e) {

            // A network failure may happen after payment succeeded.
            // Keep PAYING until the payment result is reconciled.
            // Do not automatically retry and risk a duplicate charge.

            log.error(
                    "Payment result uncertain for order {}",
                    order.getOrderNo(),
                    e
            );

            throw e;
        }

        // 3. Payment succeeded. Change PAYING -> PAID.

        if (orderMapper.transition(
                order.getId(),
                "PAYING",
                "PAID"
        ) == 0) {

            refundQuietly(order.getId());

            throw new BusinessException(
                    ErrorCode.ORDER_STATE_INVALID,
                    "Could not finalize payment. Refund initiated."
            );
        }

        // 4. Confirm seats in Event Service: HELD -> SOLD.

        long expected = itemMapper.selectCount(
                new LambdaQueryWrapper<OrderItem>()
                        .eq(OrderItem::getOrderId, order.getId())
        );

        try {

            unwrap(
                    eventClient.confirm(
                            Map.of(
                                    "holdRef", order.getOrderNo(),
                                    "expected", (int) expected
                            )
                    )
            );

        } catch (RuntimeException e) {

            log.error(
                    "CONFIRM FAILED order={}, refunding",
                    order.getOrderNo(),
                    e
            );

            refundQuietly(order.getId());

            orderMapper.transition(
                    order.getId(),
                    "PAID",
                    "FAILED"
            );

            throw e;
        }

        // 5. Generate one ticket for each seat.

        issueTickets(order.getId());

        log.info(
                "PAY order={} user={} total={}",
                order.getOrderNo(),
                userId,
                order.getTotal()
        );

        order.setStatus("PAID");

        return order;
    }

    // =========================================================
    // SETTLE AFTER A CONFIRMED PAYMENT (internal, idempotent)
    // =========================================================

    /**
     * Marks an order paid once its payment has definitively succeeded. Invoked by the payment
     * service after it settles a charge. Idempotent — a replayed confirmation finds the order
     * already PAID and changes nothing. Rejected outright if the reservation window has closed,
     * so an expired reservation can never be paid.
     */
    @Transactional
    public Order markPaid(Long orderId, MarkPaidRequest req) {

        Order order = orderMapper.selectById(orderId);

        if (order == null) {
            throw new BusinessException(
                    ErrorCode.NOT_FOUND,
                    "Order not found"
            );
        }

        // Already settled: replaying a confirmation must never issue a second ticket.
        if ("PAID".equals(order.getStatus())) {
            return order;
        }

        // The payment must not outlive the reservation. On a closed window we reject; the expiry
        // scanner releases the seats and the payment service undoes its success claim.
        if (LocalDateTime.now().isAfter(order.getDeadline())) {
            throw new BusinessException(
                    ErrorCode.ORDER_EXPIRED,
                    "The reservation expired before the payment completed"
            );
        }

        if ("EXPIRED".equals(order.getStatus())
                || "CANCELLED".equals(order.getStatus())
                || "FAILED".equals(order.getStatus())) {

            throw new BusinessException(
                    ErrorCode.ORDER_EXPIRED,
                    "Order is " + order.getStatus()
            );
        }

        String from = order.getStatus();

        if (!"HELD".equals(from) && !"PAYING".equals(from)) {
            throw new BusinessException(
                    ErrorCode.ORDER_STATE_INVALID,
                    "Order is " + from
            );
        }

        // 1. Confirm the seats in Event Service: HELD -> SOLD. Idempotent there, so a retried
        //    settlement is safe. If this throws, the order keeps its claim and the payment
        //    service retries settlement instead of leaving seats wrongly sold.

        long expected = itemMapper.selectCount(
                new LambdaQueryWrapper<OrderItem>()
                        .eq(OrderItem::getOrderId, order.getId())
        );

        unwrap(
                eventClient.confirm(
                        Map.of(
                                "holdRef", order.getOrderNo(),
                                "expected", (int) expected
                        )
                )
        );

        // 2. Move to PAID atomically from whichever claimable state it holds.

        if (orderMapper.transitionFromAny(
                order.getId(),
                List.of("HELD", "PAYING"),
                "PAID"
        ) == 0) {

            Order fresh = orderMapper.selectById(orderId);

            if (fresh != null && "PAID".equals(fresh.getStatus())) {
                return fresh;
            }

            throw new BusinessException(
                    ErrorCode.ORDER_STATE_INVALID,
                    "Order could not be settled"
            );
        }

        // 3. Tickets are issued exactly once, guarded by the PAID transition above.

        issueTickets(order.getId());

        log.info(
                "SETTLE order={} paymentRef={} paymentId={}",
                order.getOrderNo(),
                req == null ? null : req.paymentRef(),
                req == null ? null : req.paymentId()
        );

        order.setStatus("PAID");

        return order;
    }

    // =========================================================
    // GENERATE TICKETS
    // =========================================================

    private void issueTickets(Long orderId) {

        long already = ticketMapper.selectCount(
                new LambdaQueryWrapper<Ticket>()
                        .eq(Ticket::getOrderId, orderId)
        );

        if (already > 0) {
            // Idempotent: never mint a second ticket for an order that already has them.
            return;
        }

        List<OrderItem> items = itemMapper.selectList(
                new LambdaQueryWrapper<OrderItem>()
                        .eq(OrderItem::getOrderId, orderId)
        );

        for (OrderItem item : items) {

            Ticket ticket = new Ticket();

            ticket.setOrderId(orderId);
            ticket.setSeatId(item.getSeatId());

            ticket.setCode(
                    "TK"
                            + UUID.randomUUID()
                            .toString()
                            .replace("-", "")
                            .substring(0, 12)
                            .toUpperCase()
            );

            ticketMapper.insert(ticket);
        }

        log.info(
                "TICKETS generated for order={} count={}",
                orderId,
                items.size()
        );
    }

    // =========================================================
    // CANCEL ORDER
    // =========================================================

    public Order cancel(Long userId, Long orderId) {

        Order order = requireOwn(userId, orderId);

        if (orderMapper.transition(
                order.getId(),
                "HELD",
                "CANCELLED"
        ) == 0) {

            throw new BusinessException(
                    ErrorCode.ORDER_STATE_INVALID,
                    "Only a held order can be cancelled"
            );
        }

        releaseQuietly(order.getOrderNo());

        log.info(
                "CANCEL order={} user={}",
                order.getOrderNo(),
                userId
        );

        order.setStatus("CANCELLED");

        return order;
    }

    // =========================================================
    // EXPIRE OVERDUE ORDERS
    // =========================================================

    public int expireOverdue() {

        List<Order> overdue = orderMapper.selectList(
                new LambdaQueryWrapper<Order>()
                        .eq(Order::getStatus, "HELD")
                        .lt(
                                Order::getDeadline,
                                LocalDateTime.now()
                        )
        );

        int count = 0;

        for (Order order : overdue) {

            if (orderMapper.transition(
                    order.getId(),
                    "HELD",
                    "EXPIRED"
            ) == 0) {
                continue;
            }

            try {

                unwrap(
                        eventClient.release(
                                Map.of("holdRef", order.getOrderNo())
                        )
                );

                log.info(
                        "EXPIRE order={}",
                        order.getOrderNo()
                );

                count++;

            } catch (RuntimeException e) {

                log.error(
                        "Release failed for {}, will retry",
                        order.getOrderNo(),
                        e
                );

                orderMapper.transition(
                        order.getId(),
                        "EXPIRED",
                        "HELD"
                );
            }
        }

        return count;
    }

    // =========================================================
    // LIST ORDERS
    // =========================================================

    public List<Order> list(Long userId, String status) {

        LambdaQueryWrapper<Order> wrapper =
                new LambdaQueryWrapper<Order>()
                        .eq(Order::getUserId, userId);

        if (status != null && !status.isBlank()) {

            wrapper.eq(
                    Order::getStatus,
                    status.toUpperCase()
            );
        }

        return orderMapper.selectList(
                wrapper.orderByDesc(Order::getId)
        );
    }

    // =========================================================
    // ORDER DETAILS
    // =========================================================

    public OrderDetail detail(Long userId, Long orderId) {

        Order order = requireOwn(userId, orderId);

        List<OrderItem> items = itemMapper.selectList(
                new LambdaQueryWrapper<OrderItem>()
                        .eq(OrderItem::getOrderId, order.getId())
        );

        List<Ticket> tickets = ticketMapper.selectList(
                new LambdaQueryWrapper<Ticket>()
                        .eq(Ticket::getOrderId, order.getId())
        );

        UserProfile user = unwrap(
                userClient.get(order.getUserId())
        );

        EventDto event = unwrap(
                eventQueryClient.get(order.getEventId())
        );

        PaymentDto payment = unwrap(
                paymentClient.byOrder(order.getId())
        );

        return new OrderDetail(
                order,
                items,
                user,
                event,
                payment,
                tickets
        );
    }

    // =========================================================
    // INTERNAL ORDER LOOKUP
    // =========================================================

    public Order internalGet(Long orderId) {

        Order order = orderMapper.selectById(orderId);

        if (order == null) {
            throw new BusinessException(
                    ErrorCode.NOT_FOUND,
                    "Order not found"
            );
        }

        return order;
    }

    /** Slim view for the payment service; never exposes the full order graph. */
    public OrderInfo internalGetInfo(Long orderId) {
        return OrderInfo.of(internalGet(orderId));
    }

    /** Internal settle entry point used by the payment service after a confirmed charge. */
    public OrderInfo settlePayment(Long orderId, MarkPaidRequest req) {
        return OrderInfo.of(markPaid(orderId, req));
    }

    // =========================================================
    // COMMON HELPERS
    // =========================================================

    private Order requireOwn(Long userId, Long orderId) {

        Order order = orderMapper.selectById(orderId);

        if (order == null ||
                !userId.equals(order.getUserId())) {

            throw new BusinessException(
                    ErrorCode.NOT_FOUND,
                    "Order not found"
            );
        }

        return order;
    }

    private void releaseQuietly(String holdRef) {

        try {

            unwrap(
                    eventClient.release(
                            Map.of("holdRef", holdRef)
                    )
            );

        } catch (RuntimeException e) {

            log.error(
                    "Could not release seats for {}",
                    holdRef,
                    e
            );
        }
    }

    private void refundQuietly(Long orderId) {

        try {

            unwrap(
                    paymentClient.refund(
                            new RefundPaymentRequest(orderId)
                    )
            );

        } catch (RuntimeException e) {

            log.error(
                    "REFUND FAILED for order id {} - needs manual attention",
                    orderId,
                    e
            );
        }
    }

    private <T> T unwrap(Result<T> result) {

        if (result == null) {
            throw new BusinessException(
                    ErrorCode.SERVICE_BUSY
            );
        }

        if (result.getCode() != 0) {

            ErrorCode errorCode =
                    ErrorCode.fromCode(result.getCode());

            throw new BusinessException(
                    errorCode != null
                            ? errorCode
                            : ErrorCode.SERVICE_BUSY,
                    result.getMessage()
            );
        }

        return result.getData();
    }

    // =========================================================
    // PAYMENT SERVICE CALL WITH SENTINEL
    // =========================================================

    private PaymentDto callPayment(PayPaymentRequest request) {

        Entry entry;

        try {

            entry = SphU.entry(
                    SentinelConfig.PAY_RESOURCE
            );

        } catch (BlockException e) {

            log.warn(
                    "Payment circuit is OPEN, rejecting request"
            );

            throw new BusinessException(
                    ErrorCode.SERVICE_BUSY,
                    "Payment is temporarily unavailable"
            );
        }

        try {

            return unwrap(
                    paymentClient.pay(request)
            );

        } catch (BusinessException e) {

            throw e;

        } catch (RuntimeException e) {

            Tracer.trace(e);

            throw e;

        } finally {

            entry.exit();
        }
    }
}
