package com.seathold.payment.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.seathold.payment.entity.Payment;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface PaymentMapper extends BaseMapper<Payment> {

    // claim the refund: only one caller can move SUCCESS -> REFUNDED
    @Update("UPDATE t_payment SET status = 'REFUNDED' WHERE order_id = #{orderId} AND status = 'SUCCESS'")
    int markRefunded(@Param("orderId") Long orderId);

    // undo the claim if the wallet credit failed
    @Update("UPDATE t_payment SET status = 'SUCCESS' WHERE order_id = #{orderId} AND status = 'REFUNDED'")
    int undoRefund(@Param("orderId") Long orderId);
}