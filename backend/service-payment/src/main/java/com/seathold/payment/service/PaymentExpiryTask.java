package com.seathold.payment.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Moves stale CREATED/PROCESSING intents to EXPIRED once their expires_at has passed. */
@Component
public class PaymentExpiryTask {
    private static final Logger log = LoggerFactory.getLogger(PaymentExpiryTask.class);

    private final PaymentIntentService paymentIntentService;

    public PaymentExpiryTask(PaymentIntentService paymentIntentService) {
        this.paymentIntentService = paymentIntentService;
    }

    // 10 seconds after the previous scan finished
    @Scheduled(fixedDelay = 10000)
    public void scan() {
        int expired = paymentIntentService.expireOverdue();
        if (expired > 0) {
            log.info("EXPIRE {} stale payment intent(s)", expired);
        }
    }
}
