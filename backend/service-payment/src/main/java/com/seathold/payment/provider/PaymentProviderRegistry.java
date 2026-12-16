package com.seathold.payment.provider;

import com.seathold.common.BusinessException;
import com.seathold.common.ErrorCode;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Small registry that resolves a {@link PaymentProvider} from either a payment method
 * (create intent) or a provider code (callback URL).
 */
@Component
public class PaymentProviderRegistry {

    private final Map<String, PaymentProvider> byMethod = new HashMap<>();
    private final Map<String, PaymentProvider> byCode = new HashMap<>();

    public PaymentProviderRegistry(List<PaymentProvider> providers) {
        for (PaymentProvider p : providers) {
            byCode.put(p.name(), p);
            for (String m : p.methods()) {
                PaymentProvider previous = byMethod.put(m, p);
                if (previous != null) {
                    throw new IllegalStateException("Two providers claim the method '" + m + "'");
                }
            }
        }
    }

    public PaymentProvider forMethod(String method) {
        PaymentProvider p = byMethod.get(method);
        if (p == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "Unsupported payment method: " + method);
        }
        return p;
    }

    public PaymentProvider forProvider(String code) {
        PaymentProvider p = byCode.get(code);
        if (p == null) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "Unknown payment provider: " + code);
        }
        return p;
    }

    public Set<String> methods() {
        return byMethod.keySet();
    }
}
