package com.seathold.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("t_ticket")
public class Ticket {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long orderId;
    private Long seatId;
    private String code;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getOrderId() { return orderId; }
    public void setOrderId(Long orderId) { this.orderId = orderId; }
    public Long getSeatId() { return seatId; }
    public void setSeatId(Long seatId) { this.seatId = seatId; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
}