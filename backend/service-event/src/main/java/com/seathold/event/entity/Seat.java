package com.seathold.event.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;

@TableName("t_seat")
public class Seat {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long eventId;
    private Integer rowNo;
    private Integer colNo;
    private BigDecimal price;
    private String status;     // AVAILABLE, HELD, SOLD
    private String holdRef;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getEventId() { return eventId; }
    public void setEventId(Long eventId) { this.eventId = eventId; }
    public Integer getRowNo() { return rowNo; }
    public void setRowNo(Integer rowNo) { this.rowNo = rowNo; }
    public Integer getColNo() { return colNo; }
    public void setColNo(Integer colNo) { this.colNo = colNo; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getHoldRef() { return holdRef; }
    public void setHoldRef(String holdRef) { this.holdRef = holdRef; }
}