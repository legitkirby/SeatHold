package com.seathold.event.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@TableName("t_event")
public class Event {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private String venue;
    private String city;          // display city, e.g. "Shanghai"
    private String category;      // football | basketball | tennis | motorsport | esports
                                  // | boxing | volleyball | concert | festival | theatre
                                  // | comedy | live | cultural
    private String description;   // short editorial copy
    private String imageUrl;      // cover artwork reference (local /art/*.jpg or https URL)
    private LocalDateTime startTime;
    private String status;        // ON_SALE
    private BigDecimal price;
    private Integer rowsCount;
    private Integer colsCount;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getVenue() { return venue; }
    public void setVenue(String venue) { this.venue = venue; }
    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public LocalDateTime getStartTime() { return startTime; }
    public void setStartTime(LocalDateTime startTime) { this.startTime = startTime; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    public Integer getRowsCount() { return rowsCount; }
    public void setRowsCount(Integer rowsCount) { this.rowsCount = rowsCount; }
    public Integer getColsCount() { return colsCount; }
    public void setColsCount(Integer colsCount) { this.colsCount = colsCount; }
}
