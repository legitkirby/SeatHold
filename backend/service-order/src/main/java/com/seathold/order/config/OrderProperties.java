package com.seathold.order.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.stereotype.Component;

@Component
@RefreshScope
@ConfigurationProperties(prefix = "seathold.order")
public class OrderProperties {
    private long holdSeconds = 120;
    private int maxSeatsPerOrder = 4;

    public long getHoldSeconds() { return holdSeconds; }
    public void setHoldSeconds(long holdSeconds) { this.holdSeconds = holdSeconds; }
    public int getMaxSeatsPerOrder() { return maxSeatsPerOrder; }
    public void setMaxSeatsPerOrder(int maxSeatsPerOrder) { this.maxSeatsPerOrder = maxSeatsPerOrder; }
}