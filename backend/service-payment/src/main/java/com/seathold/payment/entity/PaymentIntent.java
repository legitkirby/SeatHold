package com.seathold.payment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A SANDBOX payment intent. Never carries card/bank data - raw PANs and CVVs must never reach us.
 *
 * <p>Kept in its own table, separate from the legacy {@code t_payment} written by the original
 * {@code /internal/payments} endpoints, so those contracts keep working unchanged.</p>
 */
@TableName("t_payment_intent")
public class PaymentIntent {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long orderId;          // null for top-ups
    private Long userId;
    private BigDecimal amount;
    private String currency;       // ISO-4217, e.g. CNY
    private String purpose;        // ORDER | TOPUP
    private String method;         // card | applepay | googlepay | alipay | wechat | wallet
    private String provider;       // sandbox | wallet (a real one would be stripe/alipay/...)
    private String providerRef;    // the provider transaction reference
    private String status;         // CREATED | PROCESSING | SUCCEEDED | FAILED | CANCELLED | EXPIRED
    private String mode;           // SANDBOX | STRIPE
    private String sandboxToken;   // sandbox confirmation token
    private String sandboxPayload; // sandbox confirmation payload (also the QR payload)
    private String clientSecret;   // live-PSP confirmation secret (Stripe Elements), null for sandbox
    private LocalDateTime createdAt;
    private LocalDateTime expiresAt;
    private LocalDateTime updatedAt;
    private LocalDateTime settledAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getOrderId() { return orderId; }
    public void setOrderId(Long orderId) { this.orderId = orderId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public String getPurpose() { return purpose; }
    public void setPurpose(String purpose) { this.purpose = purpose; }
    public String getMethod() { return method; }
    public void setMethod(String method) { this.method = method; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getProviderRef() { return providerRef; }
    public void setProviderRef(String providerRef) { this.providerRef = providerRef; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
    public String getSandboxToken() { return sandboxToken; }
    public void setSandboxToken(String sandboxToken) { this.sandboxToken = sandboxToken; }
    public String getSandboxPayload() { return sandboxPayload; }
    public void setSandboxPayload(String sandboxPayload) { this.sandboxPayload = sandboxPayload; }
    public String getClientSecret() { return clientSecret; }
    public void setClientSecret(String clientSecret) { this.clientSecret = clientSecret; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    public LocalDateTime getSettledAt() { return settledAt; }
    public void setSettledAt(LocalDateTime settledAt) { this.settledAt = settledAt; }
}
