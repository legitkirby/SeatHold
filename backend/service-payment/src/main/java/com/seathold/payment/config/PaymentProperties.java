package com.seathold.payment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * Payment configuration.
 *
 * <p>Card payments run through Stripe in TEST mode when {@code payment.stripe.secret-key} is set;
 * with no key the card methods fall back to the built-in sandbox. Alipay, WeChat and the wallet have
 * no real merchant accounts and stay simulated. Adding another real provider is just another
 * {@link com.seathold.payment.provider.PaymentProvider} bean.</p>
 */
@Component
@ConfigurationProperties(prefix = "payment")
public class PaymentProperties {
    /** Enables the SANDBOX-only simulate endpoint (POST /api/payments/{id}/simulate). */
    private boolean sandbox = true;
    /** HMAC-SHA256 secret used to sign/verify sandbox callback bodies (X-Sandbox-Signature). */
    private String secret = "seathold-sandbox-hmac-secret-change-me";
    /** How long a created intent stays payable before the scheduler marks it EXPIRED. */
    private long expiryMinutes = 15;
    /** ISO-4217 currency code stored on every payment. */
    private String currency = "CNY";
    /** Upper bound for a self-service TOPUP (client supplied amount). */
    private BigDecimal maxTopupAmount = new BigDecimal("10000");
    /** Advertised payment methods (each must be backed by a PaymentProvider bean). */
    private List<String> providers = List.of("card", "applepay", "googlepay", "alipay", "wechat", "wallet");

    /** Stripe (test mode) credentials. When no secret key is set the card methods stay on the sandbox. */
    private Stripe stripe = new Stripe();

    /** True once a Stripe secret key is configured, in which case card / wallet card methods use Stripe. */
    public boolean isStripeEnabled() {
        return stripe != null && stripe.getSecretKey() != null && !stripe.getSecretKey().isBlank();
    }

    public Stripe getStripe() { return stripe; }
    public void setStripe(Stripe stripe) { this.stripe = stripe; }

    /** Stripe keys. All three come from the dashboard (test mode) and are supplied via the environment. */
    public static class Stripe {
        private String secretKey = "";        // sk_test_...
        private String publishableKey = "";   // pk_test_...
        private String webhookSecret = "";    // whsec_... (used to verify the callback signature)

        public String getSecretKey() { return secretKey; }
        public void setSecretKey(String secretKey) { this.secretKey = secretKey; }
        public String getPublishableKey() { return publishableKey; }
        public void setPublishableKey(String publishableKey) { this.publishableKey = publishableKey; }
        public String getWebhookSecret() { return webhookSecret; }
        public void setWebhookSecret(String webhookSecret) { this.webhookSecret = webhookSecret; }
    }

    public boolean isSandbox() { return sandbox; }
    public void setSandbox(boolean sandbox) { this.sandbox = sandbox; }
    public String getSecret() { return secret; }
    public void setSecret(String secret) { this.secret = secret; }
    public long getExpiryMinutes() { return expiryMinutes; }
    public void setExpiryMinutes(long expiryMinutes) { this.expiryMinutes = expiryMinutes; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public BigDecimal getMaxTopupAmount() { return maxTopupAmount; }
    public void setMaxTopupAmount(BigDecimal maxTopupAmount) { this.maxTopupAmount = maxTopupAmount; }
    public List<String> getProviders() { return providers; }
    public void setProviders(List<String> providers) { this.providers = providers; }
}
