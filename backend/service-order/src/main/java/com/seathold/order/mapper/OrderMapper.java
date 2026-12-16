package com.seathold.order.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.seathold.order.entity.Order;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;

public interface OrderMapper extends BaseMapper<Order> {

    // 1 row = I made this transition, 0 rows = the order was not in state `from`
    @Update("UPDATE t_order SET status = #{to} WHERE id = #{id} AND status = #{from}")
    int transition(@Param("id") Long id, @Param("from") String from, @Param("to") String to);

    // Atomic transition from any of several accepted source states. Used by settlement, where an
    // order may still be HELD (intent flow) or already PAYING (legacy pay flow) when paid.
    @Update("<script>UPDATE t_order SET status = #{to} WHERE id = #{id} AND status IN " +
            "<foreach item='s' collection='from' open='(' separator=',' close=')'>#{s}</foreach>" +
            "</script>")
    int transitionFromAny(@Param("id") Long id,
                          @Param("from") Collection<String> from,
                          @Param("to") String to);
}