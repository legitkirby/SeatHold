package com.seathold.payment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.seathold.payment.entity.PaymentIntent;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

public interface PaymentIntentMapper extends BaseMapper<PaymentIntent> {

    /**
     * Single-winner claim: only the caller that moves a non-terminal intent to a terminal status
     * gets 1 row back and is allowed to run the one-time settlement side effects.
     */
    @Update("UPDATE t_payment_intent SET status = #{status}, " +
            "provider_ref = #{providerRef,jdbcType=VARCHAR}, " +
            "updated_at = #{now}, settled_at = #{settledAt,jdbcType=TIMESTAMP} " +
            "WHERE id = #{id} AND status IN ('CREATED','PROCESSING')")
    int claim(@Param("id") Long id, @Param("status") String status,
              @Param("providerRef") String providerRef,
              @Param("now") LocalDateTime now, @Param("settledAt") LocalDateTime settledAt);

    /** Undo a SUCCEEDED claim when the wallet credit failed, so a retry can settle again. */
    @Update("UPDATE t_payment_intent SET status = 'PROCESSING', settled_at = NULL, updated_at = #{now} " +
            "WHERE id = #{id} AND status = 'SUCCEEDED'")
    int releaseSuccessClaim(@Param("id") Long id, @Param("now") LocalDateTime now);

    /** Force an intent to FAILED (used when an instantly-charged wallet payment cannot be settled). */
    @Update("UPDATE t_payment_intent SET status = 'FAILED', settled_at = NULL, updated_at = #{now} " +
            "WHERE id = #{id}")
    int markFailed(@Param("id") Long id, @Param("now") LocalDateTime now);

    /** Scheduled/on-read expiry: stale non-terminal intents become EXPIRED. */
    @Update("UPDATE t_payment_intent SET status = 'EXPIRED', updated_at = #{now} " +
            "WHERE status IN ('CREATED','PROCESSING') AND expires_at < #{now}")
    int expireStale(@Param("now") LocalDateTime now);
}
