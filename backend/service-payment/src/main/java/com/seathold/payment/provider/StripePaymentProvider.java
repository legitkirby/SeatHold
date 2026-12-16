package com.seathold.payment.provider;

import com.seathold.common.BusinessException;
import com.seathold.common.ErrorCode;
import com.seathold.payment.config.PaymentProperties;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.model.StripeObject;
import com.stripe.net.Webhook;
import com.stripe.param.PaymentIntentCreateParams;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Set;

/**
 * The live card provider: Stripe in TEST mode.
 *
 * <p>Card / Apple Pay / Google Pay are entered on the client through Stripe Elements, using the
 * {@code clientSecret} minted here. Money only ever moves on a Stripe-signed event: the browser is
 * never trusted. A payment therefore becomes SUCCEEDED either through Stripe's webhook
 * ({@code POST /api/payments/callback/stripe}) or through an explicit reconcile
 * ({@code POST /api/payments/{id}/sync}), which asks Stripe directly — handy when a local dev
 * machine has no publicly reachable webhook URL.</p>
 *
 * <p>The bean is registered only when a secret key is present ({@code payment.stripe.secret-key}),
 * so the app still boots and runs the sandbox flow out of the box.</p>
 */
@Component
@ConditionalOnExpression("'${payment.stripe.secret-key:}' != ''")
public class StripePaymentProvider implements PaymentProvider {

    public static final String CODE = "stripe";

    private final PaymentProperties props;

    public StripePaymentProvider(PaymentProperties props) {
        this.props = props;
        com.stripe.Stripe.apiKey = props.getStripe().getSecretKey();
    }

    @Override
    public String name() {
        return CODE;
    }

    @Override
    public String mode() {
        return "STRIPE";
    }

    @Override
    public Set<String> methods() {
        return Set.of("card", "applepay", "googlepay");
    }

    @Override
    public ChargeResult createCharge(ChargeRequest request) {
        PaymentIntentCreateParams params = PaymentIntentCreateParams.builder()
                .setAmount(toMinorUnits(request.amount()))
                .setCurrency(request.currency().toLowerCase())
                .setDescription("SeatHold " + request.purpose().toLowerCase() + " #" + request.intentId())
                // let the Payment Element offer card + Apple Pay / Google Pay in one place
                .setAutomaticPaymentMethods(
                        PaymentIntentCreateParams.AutomaticPaymentMethods.builder().setEnabled(true).build())
                .putMetadata("intentId", String.valueOf(request.intentId()))
                .putMetadata("purpose", request.purpose())
                .putMetadata("userId", String.valueOf(request.userId()))
                .build();
        try {
            PaymentIntent pi = PaymentIntent.create(params);
            // providerRef = pi_...; the client secret drives the Stripe Element on the client.
            return new ChargeResult(pi.getId(), "PROCESSING", pi.getClientSecret(), null);
        } catch (StripeException e) {
            throw new BusinessException(ErrorCode.SERVICE_BUSY, "Stripe: " + e.getMessage());
        }
    }

    @Override
    public ProviderOutcome verify(VerifyRequest request) {
        String secret = props.getStripe().getWebhookSecret();
        if (secret == null || secret.isBlank()) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Stripe webhook signing secret is not configured");
        }
        Event event;
        try {
            event = Webhook.constructEvent(request.rawBody(), request.signature(), secret);
        } catch (SignatureVerificationException e) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Invalid Stripe signature");
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "Malformed Stripe event");
        }
        String status = switch (event.getType()) {
            case "payment_intent.succeeded" -> "SUCCEEDED";
            case "payment_intent.payment_failed" -> "FAILED";
            case "payment_intent.canceled" -> "CANCELLED";
            default -> null;                       // any other event needs no action
        };
        if (status == null) {
            return null;
        }
        StripeObject object = event.getDataObjectDeserializer().getObject().orElse(null);
        if (!(object instanceof PaymentIntent pi)) {
            return null;                           // unreadable/unknown payload: acknowledge, do nothing
        }
        return new ProviderOutcome(null, pi.getId(), status, "stripe " + status);
    }

    @Override
    public ProviderOutcome poll(String providerRef) {
        if (providerRef == null || providerRef.isBlank()) {
            return null;
        }
        try {
            PaymentIntent pi = PaymentIntent.retrieve(providerRef);
            String status = switch (pi.getStatus()) {
                case "succeeded" -> "SUCCEEDED";
                case "canceled" -> "CANCELLED";
                default -> null;                   // still awaiting action / processing
            };
            return status == null ? null : new ProviderOutcome(null, pi.getId(), status, "stripe " + status);
        } catch (StripeException e) {
            throw new BusinessException(ErrorCode.SERVICE_BUSY, "Stripe: " + e.getMessage());
        }
    }

    /** Stripe wants the smallest currency unit; CNY's minor unit is the fen (×100). */
    private long toMinorUnits(BigDecimal amount) {
        return amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }
}
