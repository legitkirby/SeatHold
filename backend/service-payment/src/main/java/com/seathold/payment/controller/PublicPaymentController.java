package com.seathold.payment.controller;

import com.seathold.common.Result;
import com.seathold.payment.dto.CreateIntentRequest;
import com.seathold.payment.dto.PaymentConfigView;
import com.seathold.payment.dto.PaymentIntentView;
import com.seathold.payment.dto.SimulateRequest;
import com.seathold.payment.service.PaymentIntentService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Public (through the gateway) payment API. Card / Apple Pay / Google Pay run through Stripe in test
 * mode; the remaining methods are simulated. The only unauthenticated route is the provider callback,
 * which the gateway lets through and which is instead authenticated by the provider signature.
 */
@RestController
@RequestMapping("/api/payments")
public class PublicPaymentController {
    private final PaymentIntentService paymentIntentService;

    public PublicPaymentController(PaymentIntentService paymentIntentService) {
        this.paymentIntentService = paymentIntentService;
    }

    @GetMapping("/config")
    public Result<PaymentConfigView> config() {
        return Result.ok(paymentIntentService.config());
    }

    @PostMapping("/intents")
    public Result<PaymentIntentView> createIntent(@RequestHeader("X-User-Id") Long userId,
                                                  @Valid @RequestBody CreateIntentRequest req) {
        return Result.ok(paymentIntentService.createIntent(userId, req));
    }

    @GetMapping("/{id}")
    public Result<PaymentIntentView> get(@RequestHeader("X-User-Id") Long userId, @PathVariable Long id) {
        return Result.ok(paymentIntentService.get(userId, id));
    }

    @GetMapping
    public Result<List<PaymentIntentView>> list(@RequestHeader("X-User-Id") Long userId) {
        return Result.ok(paymentIntentService.list(userId));
    }

    @PostMapping("/{id}/simulate")
    public Result<PaymentIntentView> simulate(@RequestHeader("X-User-Id") Long userId,
                                              @PathVariable Long id,
                                              @Valid @RequestBody SimulateRequest req) {
        return Result.ok(paymentIntentService.simulate(userId, id, req.outcome()));
    }

    /** Reconcile a live charge against the provider (no webhook needed); a no-op once terminal. */
    @PostMapping("/{id}/sync")
    public Result<PaymentIntentView> sync(@RequestHeader("X-User-Id") Long userId,
                                          @PathVariable Long id) {
        return Result.ok(paymentIntentService.sync(userId, id));
    }

    @PostMapping("/callback/{provider}")
    public Result<PaymentIntentView> callback(@PathVariable String provider,
                                              @RequestHeader(value = "X-Sandbox-Signature", required = false) String sandboxSignature,
                                              @RequestHeader(value = "Stripe-Signature", required = false) String stripeSignature,
                                              @RequestBody String rawBody) {
        String signature = sandboxSignature != null ? sandboxSignature : stripeSignature;
        return Result.ok(paymentIntentService.handleCallback(provider, rawBody, signature));
    }
}
