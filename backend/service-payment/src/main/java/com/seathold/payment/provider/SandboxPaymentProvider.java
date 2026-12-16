package com.seathold.payment.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seathold.common.BusinessException;
import com.seathold.common.ErrorCode;
import com.seathold.payment.config.PaymentProperties;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.UUID;

/**
 * The SANDBOX provider: a stand-in for card / Apple Pay / Google Pay / Alipay / WeChat.
 *
 * <p>It performs no real network call. {@code createCharge} mints a fake provider reference and a
 * QR payload; the outcome is later driven by the simulate endpoint or the signed sandbox callback,
 * which both flow through {@link #verify(VerifyRequest)}.</p>
 */
@Component
public class SandboxPaymentProvider implements PaymentProvider {

    public static final String CODE = "sandbox";

    private final PaymentProperties props;
    private final ObjectMapper objectMapper;

    public SandboxPaymentProvider(PaymentProperties props, ObjectMapper objectMapper) {
        this.props = props;
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return CODE;
    }

    @Override
    public Set<String> methods() {
        // Once a real card provider (Stripe) is configured it owns the card rails, so the sandbox
        // keeps only the QR methods. Two providers may never claim the same method.
        if (props.isStripeEnabled()) {
            return Set.of("alipay", "wechat");
        }
        return Set.of("card", "applepay", "googlepay", "alipay", "wechat");
    }

    @Override
    public ChargeResult createCharge(ChargeRequest request) {
        String ref = "sbx_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        String token = UUID.randomUUID().toString().replace("-", "");
        // A string a client can render as a QR code; it points back at our own sandbox, nothing else.
        String payload = "seathold-sandbox://pay?intentId=" + request.intentId()
                + "&method=" + request.method()
                + "&amount=" + request.amount()
                + "&currency=" + request.currency()
                + "&ref=" + ref;
        return new ChargeResult(ref, "PROCESSING", token, payload);
    }

    @Override
    public ProviderOutcome verify(VerifyRequest request) {
        if (!SandboxSigner.verify(props.getSecret(), request.rawBody(), request.signature())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Invalid sandbox signature");
        }
        SandboxCallbackBody body;
        try {
            body = objectMapper.readValue(request.rawBody(), SandboxCallbackBody.class);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "Malformed sandbox callback body");
        }
        String status = switch (body.outcome() == null ? "" : body.outcome().toLowerCase()) {
            case "success", "succeed", "succeeded" -> "SUCCEEDED";
            case "fail", "failure", "failed" -> "FAILED";
            case "cancel", "cancelled", "canceled" -> "CANCELLED";
            default -> throw new BusinessException(ErrorCode.INVALID_INPUT, "Unknown outcome: " + body.outcome());
        };
        return new ProviderOutcome(body.intentId(), body.providerRef(), status, "sandbox " + status);
    }

    /** The body a sandbox callback (or the simulate endpoint) posts. */
    public record SandboxCallbackBody(Long intentId, String providerRef, String outcome) {
    }
}
