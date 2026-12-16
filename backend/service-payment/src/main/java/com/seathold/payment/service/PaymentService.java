package com.seathold.payment.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.seathold.common.BusinessException;
import com.seathold.common.ErrorCode;
import com.seathold.common.Result;
import com.seathold.payment.client.UserClient;
import com.seathold.payment.dto.AmountRequest;
import com.seathold.payment.entity.Payment;
import com.seathold.payment.mapper.PaymentMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class PaymentService {
    private final PaymentMapper paymentMapper;
    private final UserClient userClient;

    public PaymentService(PaymentMapper paymentMapper, UserClient userClient) {
        this.paymentMapper = paymentMapper;
        this.userClient = userClient;
    }

    public Payment pay(Long orderId, Long userId, BigDecimal amount) {
        Payment p = new Payment();
        p.setOrderId(orderId);
        p.setUserId(userId);
        p.setAmount(amount);
        p.setStatus("PROCESSING");
        try {
            paymentMapper.insert(p);              // UNIQUE(order_id): second payment of the same order fails here
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.ORDER_STATE_INVALID,
                    "This order is already paid or being paid");
        }

        try {
            unwrap(userClient.debit(userId, new AmountRequest(amount)));
        } catch (RuntimeException e) {
            paymentMapper.deleteById(p.getId());  // nothing was charged: free the order for a retry
            throw e;
        }

        p.setStatus("SUCCESS");
        paymentMapper.updateById(p);
        return p;
    }

    public Payment refund(Long orderId) {
        Payment p = paymentMapper.selectOne(
                new LambdaQueryWrapper<Payment>().eq(Payment::getOrderId, orderId));
        if (p == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Payment not found");
        }
        if (paymentMapper.markRefunded(orderId) == 0) {   // only one refund can ever win
            throw new BusinessException(ErrorCode.ORDER_STATE_INVALID, "Payment is not refundable");
        }
        try {
            unwrap(userClient.credit(p.getUserId(), new AmountRequest(p.getAmount())));
        } catch (RuntimeException e) {
            paymentMapper.undoRefund(orderId);            // money did not move: allow another attempt
            throw e;
        }
        p.setStatus("REFUNDED");
        return p;
    }

    // The user service answers HTTP 200 even for business errors, with code != 0 in the body.
    // Turn that back into an exception carrying the same business code.
    private <T> T unwrap(Result<T> r) {
        if (r == null) {
            throw new BusinessException(ErrorCode.SERVICE_BUSY);
        }
        if (r.getCode() != 0) {
            ErrorCode ec = ErrorCode.fromCode(r.getCode());
            throw new BusinessException(ec != null ? ec : ErrorCode.SERVICE_BUSY, r.getMessage());
        }
        return r.getData();
    }
    public Payment find(Long orderId) {
        return paymentMapper.selectOne(new LambdaQueryWrapper<Payment>().eq(Payment::getOrderId, orderId));
    }
}