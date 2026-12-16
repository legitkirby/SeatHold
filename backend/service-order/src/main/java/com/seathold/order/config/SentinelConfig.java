package com.seathold.order.config;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRule;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeRuleManager;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class SentinelConfig {

    public static final String HOLD_RESOURCE = "order-hold";
    public static final String PAY_RESOURCE = "call-payment";

    @PostConstruct
    public void initRules() {
        // rate limit: at most 5 hold requests per second
        FlowRule flow = new FlowRule(HOLD_RESOURCE);
        flow.setGrade(RuleConstant.FLOW_GRADE_QPS);
        flow.setCount(5);
        FlowRuleManager.loadRules(List.of(flow));

        // circuit breaker: open for 10s when >= 50% of at least 5 calls in 10s fail
        DegradeRule degrade = new DegradeRule(PAY_RESOURCE);
        degrade.setGrade(RuleConstant.DEGRADE_GRADE_EXCEPTION_RATIO);
        degrade.setCount(0.5);
        degrade.setMinRequestAmount(5);
        degrade.setStatIntervalMs(10_000);
        degrade.setTimeWindow(10);
        DegradeRuleManager.loadRules(List.of(degrade));
    }
}