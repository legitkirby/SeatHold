package com.seathold.payment.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seathold.common.BusinessException;
import com.seathold.common.ErrorCode;
import com.seathold.common.Result;
import com.seathold.payment.client.OrderClient;
import com.seathold.payment.client.UserClient;
import com.seathold.payment.config.PaymentProperties;
import com.seathold.payment.dto.AmountRequest;
import com.seathold.payment.dto.CreateIntentRequest;
import com.seathold.payment.dto.MarkPaidRequest;
import com.seathold.payment.dto.OrderInfo;
import com.seathold.payment.dto.PaymentConfigView;
import com.seathold.payment.dto.PaymentIntentView;
import com.seathold.payment.entity.PaymentIntent;
import com.seathold.payment.mapper.PaymentIntentMapper;
import com.seathold.payment.provider.ChargeRequest;
import com.seathold.payment.provider.ChargeResult;
import com.seathold.payment.provider.PaymentProvider;
import com.seathold.payment.provider.PaymentProviderRegistry;
import com.seathold.payment.provider.ProviderOutcome;
import com.seathold.payment.provider.SandboxPaymentProvider;
import com.seathold.payment.provider.SandboxSigner;
import com.seathold.payment.provider.VerifyRequest;
import com.seathold.payment.provider.WalletPaymentProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * The SANDBOX payment flow.
 *
 * <p>Intents are created here; a payment only ever becomes SUCCEEDED through a verified provider
 * callback, which the simulate endpoint deliberately re-uses. Settlement runs exactly once thanks
 * to an atomic status claim.</p>
 */
@Service
public class PaymentIntentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentIntentService.class);

    private static final String CREATED = "CREATED";
    private static final String PROCESSING = "PROCESSING";
    private static final String SUCCEEDED = "SUCCEEDED";
    private static final String EXPIRED = "EXPIRED";

    private final PaymentIntentMapper intentMapper;
    private final OrderClient orderClient;
    private final UserClient userClient;
    private final PaymentProviderRegistry registry;
    private final PaymentProperties props;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate db;

    public PaymentIntentService(PaymentIntentMapper intentMapper, OrderClient orderClient,
                                UserClient userClient, PaymentProviderRegistry registry,
                                PaymentProperties props, ObjectMapper objectMapper, JdbcTemplate db) {
        this.intentMapper = intentMapper;
        this.orderClient = orderClient;
        this.userClient = userClient;
        this.registry = registry;
        this.props = props;
        this.objectMapper = objectMapper;
        this.db = db;
    }

    // ------------------------------------------------------------- create
    public PaymentIntentView createIntent(Long userId, CreateIntentRequest req) {
        String purpose = req.purpose().trim().toUpperCase();
        String method = req.method().trim().toLowerCase();
        if (!props.getProviders().contains(method)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "Unsupported payment method: " + method);
        }
        PaymentProvider provider = registry.forMethod(method);

        Long orderId = null;
        BigDecimal amount;
        if ("ORDER".equals(purpose)) {
            if (req.orderId() == null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "orderId is required for an ORDER payment");
            }
            OrderInfo order = requireOwnOrder(userId, req.orderId());
            // Idempotency: reuse an in-flight or already successful intent for this order.
            PaymentIntent existing = findActiveOrSucceededForOrder(req.orderId());
            if (existing != null) {
                expireIfStale(existing);
                PaymentIntent fresh = intentMapper.selectById(existing.getId());
                if (CREATED.equals(fresh.getStatus()) || PROCESSING.equals(fresh.getStatus())
                        || SUCCEEDED.equals(fresh.getStatus())) {
                    return view(fresh);               // still usable, or already paid
                }
                // it had just expired: fall through and open a fresh intent
            }
            if (!"HELD".equals(order.status())) {
                throw new BusinessException(ErrorCode.ORDER_STATE_INVALID, "Order is " + order.status());
            }
            amount = order.total();               // server-side amount: the client is never trusted
            orderId = order.id();
        } else if ("TOPUP".equals(purpose)) {
            if (req.amount() == null) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "amount is required for a top-up");
            }
            if (req.amount().signum() <= 0) {
                throw new BusinessException(ErrorCode.INVALID_INPUT, "amount must be positive");
            }
            if (req.amount().compareTo(props.getMaxTopupAmount()) > 0) {
                throw new BusinessException(ErrorCode.INVALID_INPUT,
                        "amount exceeds the maximum top-up of " + props.getMaxTopupAmount());
            }
            amount = req.amount().setScale(2, RoundingMode.HALF_UP);
        } else {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "purpose must be ORDER or TOPUP");
        }

        LocalDateTime now = LocalDateTime.now();
        PaymentIntent intent = new PaymentIntent();
        intent.setOrderId(orderId);
        intent.setUserId(userId);
        intent.setAmount(amount);
        intent.setCurrency(props.getCurrency());
        intent.setPurpose(purpose);
        intent.setMethod(method);
        intent.setProvider(provider.name());
        intent.setStatus(CREATED);
        intent.setMode(provider.mode());
        intent.setCreatedAt(now);
        intent.setUpdatedAt(now);
        intent.setExpiresAt(now.plusMinutes(props.getExpiryMinutes()));
        intentMapper.insert(intent);

        ChargeResult charge;
        try {
            charge = provider.createCharge(new ChargeRequest(
                    intent.getId(), orderId, userId, amount, props.getCurrency(), purpose, method));
        } catch (RuntimeException e) {
            intentMapper.deleteById(intent.getId());   // nothing was charged: free the slot for a retry
            throw e;
        }
        intent.setProviderRef(charge.providerRef());
        intent.setSandboxToken(charge.token());
        intent.setSandboxPayload(charge.payload());
        if (!SandboxPaymentProvider.CODE.equals(provider.name())) {
            // A live PSP mints its confirmation secret here; Stripe Elements needs it client-side.
            intent.setClientSecret(charge.token());
        }

        if ("FAILED".equals(charge.status())) {
            intent.setStatus("FAILED");               // e.g. the wallet declined the debit
            intent.setUpdatedAt(LocalDateTime.now());
            intentMapper.updateById(intent);
            return view(intent);
        }
        // Pending (card/QR) or synchronous success (wallet): move to PROCESSING first so the
        // settlement claim below is the single gate that flips it to SUCCEEDED.
        intent.setStatus(PROCESSING);
        intent.setUpdatedAt(LocalDateTime.now());
        intentMapper.updateById(intent);
        if (SUCCEEDED.equals(charge.status())) {
            try {
                settle(intent, SUCCEEDED, charge.providerRef());
            } catch (RuntimeException e) {
                refundInstantCharge(intent);          // the wallet debit is already done: put it back
                throw e;
            }
        }
        return view(intentMapper.selectById(intent.getId()));
    }

    // --------------------------------------------------------------- read
    public PaymentIntentView get(Long userId, Long id) {
        PaymentIntent intent = requireOwn(userId, id);
        expireIfStale(intent);
        return view(intentMapper.selectById(intent.getId()));
    }

    /** What the client needs before rendering a payment surface: the live rail + publishable key. */
    public PaymentConfigView config() {
        return new PaymentConfigView(
                props.isStripeEnabled() ? "STRIPE" : "SANDBOX",
                props.getStripe().getPublishableKey(),
                props.getCurrency());
    }

    public List<PaymentIntentView> list(Long userId) {
        return intentMapper.selectList(new LambdaQueryWrapper<PaymentIntent>()
                        .eq(PaymentIntent::getUserId, userId)
                        .orderByDesc(PaymentIntent::getId))
                .stream().map(this::view).toList();
    }

    // ----------------------------------------------------------- simulate
    /** SANDBOX only. Re-runs the exact callback path with a body signed by our own secret. */
    public PaymentIntentView simulate(Long userId, Long id, String outcome) {
        if (!props.isSandbox()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Simulation is only available in SANDBOX mode");
        }
        PaymentIntent intent = requireOwn(userId, id);
        expireIfStale(intent);
        intent = intentMapper.selectById(id);
        if (isTerminal(intent.getStatus())) {
            throw new BusinessException(ErrorCode.ORDER_STATE_INVALID, "Payment is already " + intent.getStatus());
        }
        String raw;
        try {
            raw = objectMapper.writeValueAsString(new SandboxPaymentProvider.SandboxCallbackBody(
                    intent.getId(), intent.getProviderRef(), normalizeOutcome(outcome)));
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.SERVICE_BUSY, "Cannot build sandbox callback");
        }
        return handleCallback(intent.getProvider(), raw, SandboxSigner.sign(props.getSecret(), raw));
    }

    // ---------------------------------------------------------- reconcile
    /**
     * Ask a live provider whether a still-pending charge has settled. Needed when a webhook cannot
     * reach this deployment (e.g. local development); a no-op once the intent is terminal. Only ever
     * runs the same settlement path as the webhook, so it can never double-charge.
     */
    public PaymentIntentView sync(Long userId, Long id) {
        PaymentIntent intent = requireOwn(userId, id);
        expireIfStale(intent);
        PaymentIntent fresh = intentMapper.selectById(id);
        if (isTerminal(fresh.getStatus())) {
            return view(fresh);
        }
        PaymentProvider provider = registry.forProvider(fresh.getProvider());
        ProviderOutcome outcome = provider.poll(fresh.getProviderRef());
        if (outcome != null && outcome.status() != null) {
            settle(fresh, outcome.status(), outcome.providerRef());
        }
        return view(intentMapper.selectById(id));
    }

    // ----------------------------------------------------------- callback
    /**
     * The only trusted source of a SUCCESS. Verifies the provider signature, then settles. Duplicate
     * deliveries are ignored because a terminal intent cannot be claimed again.
     */
    public PaymentIntentView handleCallback(String providerCode, String rawBody, String signature) {
        PaymentProvider provider = registry.forProvider(providerCode);
        ProviderOutcome outcome = provider.verify(new VerifyRequest(rawBody, signature));
        if (outcome == null) {
            return null;                              // a validly signed event with nothing to act on
        }

        PaymentIntent intent = null;
        if (outcome.intentId() != null) {
            intent = intentMapper.selectById(outcome.intentId());
        }
        if (intent == null && outcome.providerRef() != null) {
            List<PaymentIntent> byRef = intentMapper.selectList(new LambdaQueryWrapper<PaymentIntent>()
                    .eq(PaymentIntent::getProviderRef, outcome.providerRef()));
            intent = byRef.isEmpty() ? null : byRef.get(0);
        }
        if (intent == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Unknown payment reference");
        }
        if (!provider.name().equals(intent.getProvider())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "Provider mismatch for this payment");
        }
        expireIfStale(intent);
        PaymentIntent fresh = intentMapper.selectById(intent.getId());
        if (isTerminal(fresh.getStatus())) {
            return view(fresh);                       // idempotent replay: never reprocess
        }
        settle(fresh, outcome.status(), outcome.providerRef());
        return view(intentMapper.selectById(intent.getId()));
    }

    // ------------------------------------------------------------ expiry
    public int expireOverdue() {
        return intentMapper.expireStale(LocalDateTime.now());
    }

    // ---------------------------------------------------------- settlement
    /**
     * Claims a non-terminal intent for {@code status} exactly once, then runs the terminal side
     * effects. FAILED / CANCELLED / EXPIRED never touch the order, the tickets or the wallet.
     */
    private void settle(PaymentIntent intent, String status, String providerRef) {
        LocalDateTime now = LocalDateTime.now();
        String ref = providerRef != null ? providerRef : intent.getProviderRef();
        LocalDateTime settledAt = SUCCEEDED.equals(status) ? now : null;

        int claimed = intentMapper.claim(intent.getId(), status, ref, now, settledAt);
        PaymentIntent current = intentMapper.selectById(intent.getId());
        if (current == null || !SUCCEEDED.equals(current.getStatus())) {
            return;                                   // not a success: nothing to settle
        }

        if ("ORDER".equals(current.getPurpose())) {
            // Idempotent on the order side, so safe to (re)run for a retried callback. If the order
            // side is momentarily unavailable, release the claim so a retry can settle again instead
            // of leaving the payment stuck in a terminal SUCCEEDED that never reached the order.
            try {
                unwrap(orderClient.markPaid(current.getOrderId(),
                        new MarkPaidRequest(current.getProviderRef(), current.getId())));
                if (claimed == 1) db.update("INSERT INTO seathold_user.t_notification(user_id,title,message,type) VALUES(?,?,?,'PAYMENT')", current.getUserId(), "Payment successful", "Payment for order " + current.getOrderId() + " completed successfully.");
            } catch (RuntimeException e) {
                intentMapper.releaseSuccessClaim(current.getId(), LocalDateTime.now());
                throw e;
            }
            log.info("SETTLED order payment id={} order={} ref={}",
                    current.getId(), current.getOrderId(), current.getProviderRef());
        } else if (claimed == 1) {
            // The single winner credits the wallet exactly once, keyed on the claim.
            try {
                unwrap(userClient.credit(current.getUserId(), new AmountRequest(current.getAmount())));
                log.info("SETTLED top-up payment id={} user={} amount={}",
                        current.getId(), current.getUserId(), current.getAmount());
            } catch (RuntimeException e) {
                intentMapper.releaseSuccessClaim(current.getId(), LocalDateTime.now());
                throw e;                              // let a retry settle again
            }
        }
    }

    /**
     * The wallet provider debits synchronously at charge time, so if the follow-up settlement
     * fails we must give the money back and refuse the payment. Best-effort: the original failure
     * is what the caller surfaces, so a refund error is logged rather than rethrown.
     */
    private void refundInstantCharge(PaymentIntent intent) {
        if (!WalletPaymentProvider.CODE.equals(intent.getProvider())) {
            return;                                   // only the wallet debits before settlement
        }
        try {
            unwrap(userClient.credit(intent.getUserId(), new AmountRequest(intent.getAmount())));
        } catch (RuntimeException e) {
            log.error("Could not refund the instant wallet debit for payment id={}: {}",
                    intent.getId(), e.getMessage());
        }
        intentMapper.markFailed(intent.getId(), LocalDateTime.now());
    }

    // ------------------------------------------------------------ helpers
    private PaymentIntent requireOwn(Long userId, Long id) {
        PaymentIntent intent = intentMapper.selectById(id);
        if (intent == null || !userId.equals(intent.getUserId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Payment not found");
        }
        return intent;
    }

    private OrderInfo requireOwnOrder(Long userId, Long orderId) {
        OrderInfo order = unwrap(orderClient.get(orderId));
        if (order == null || !userId.equals(order.userId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Order not found");
        }
        return order;
    }

    private PaymentIntent findActiveOrSucceededForOrder(Long orderId) {
        List<PaymentIntent> found = intentMapper.selectList(new LambdaQueryWrapper<PaymentIntent>()
                .eq(PaymentIntent::getOrderId, orderId)
                .in(PaymentIntent::getStatus, CREATED, PROCESSING, SUCCEEDED)
                .orderByDesc(PaymentIntent::getId));
        return found.isEmpty() ? null : found.get(0);
    }

    private void expireIfStale(PaymentIntent intent) {
        if (intent != null
                && (CREATED.equals(intent.getStatus()) || PROCESSING.equals(intent.getStatus()))
                && intent.getExpiresAt() != null
                && LocalDateTime.now().isAfter(intent.getExpiresAt())) {
            intentMapper.claim(intent.getId(), EXPIRED, intent.getProviderRef(),
                    LocalDateTime.now(), null);
        }
    }

    private boolean isTerminal(String status) {
        return SUCCEEDED.equals(status) || "FAILED".equals(status)
                || "CANCELLED".equals(status) || EXPIRED.equals(status);
    }

    private String normalizeOutcome(String outcome) {
        String v = outcome == null ? "" : outcome.trim().toLowerCase();
        return switch (v) {
            case "success", "succeed", "succeeded" -> "success";
            case "fail", "failure", "failed" -> "fail";
            case "cancel", "cancelled", "canceled" -> "cancel";
            default -> throw new BusinessException(ErrorCode.INVALID_INPUT, "outcome must be success, fail or cancel");
        };
    }

    private PaymentIntentView view(PaymentIntent i) {
        return new PaymentIntentView(i.getId(), i.getPurpose(), i.getMethod(), i.getAmount(),
                i.getCurrency(), i.getStatus(), i.getMode(), i.getProviderRef(),
                i.getClientSecret(), i.getSandboxPayload(), i.getExpiresAt(), i.getCreatedAt());
    }

    // The downstream services answer HTTP 200 even for business errors, with code != 0 in the body.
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
}
