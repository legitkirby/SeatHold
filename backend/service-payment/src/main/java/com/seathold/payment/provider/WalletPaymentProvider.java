package com.seathold.payment.provider;

import com.seathold.common.BusinessException;
import com.seathold.common.ErrorCode;
import com.seathold.common.Result;
import com.seathold.payment.client.UserClient;
import com.seathold.payment.dto.AmountRequest;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.UUID;

/**
 * The internal wallet. It has no external PSP: the user's balance IS the payment instrument, so the
 * charge is a debit against the user-service internal endpoint and it settles synchronously (there
 * is no asynchronous callback to wait for).
 */
@Component
public class WalletPaymentProvider implements PaymentProvider {

    public static final String CODE = "wallet";

    private final UserClient userClient;

    public WalletPaymentProvider(UserClient userClient) {
        this.userClient = userClient;
    }

    @Override
    public String name() {
        return CODE;
    }

    @Override
    public Set<String> methods() {
        return Set.of("wallet");
    }

    @Override
    public ChargeResult createCharge(ChargeRequest request) {
        if (!"ORDER".equals(request.purpose())) {
            // Topping the wallet up "with the wallet" would be a meaningless debit/credit pair.
            throw new BusinessException(ErrorCode.INVALID_INPUT,
                    "The wallet method can only be used to pay for an order");
        }
        String ref = "wallet_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);

        Result<?> r = userClient.debit(request.userId(), new AmountRequest(request.amount()));
        if (r == null) {
            throw new BusinessException(ErrorCode.SERVICE_BUSY);
        }
        if (r.getCode() != 0) {
            // Insufficient balance is a normal refusal, not a server error: report a failed charge.
            return new ChargeResult(ref, "FAILED", null,
                    "{\"mode\":\"sandbox\",\"provider\":\"wallet\",\"reason\":\""
                            + (r.getMessage() == null ? "declined" : r.getMessage()) + "\"}");
        }
        return new ChargeResult(ref, "SUCCEEDED", null,
                "{\"mode\":\"sandbox\",\"provider\":\"wallet\",\"result\":\"debited\"}");
    }

    @Override
    public ProviderOutcome verify(VerifyRequest request) {
        throw new BusinessException(ErrorCode.INVALID_INPUT, "The wallet provider has no callback");
    }
}
