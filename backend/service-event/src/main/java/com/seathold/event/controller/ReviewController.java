package com.seathold.event.controller;

import com.seathold.common.Result;
import com.seathold.common.BusinessException;
import com.seathold.common.ErrorCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/events/{eventId}/reviews")
public class ReviewController {
  private final JdbcTemplate db;
  public ReviewController(JdbcTemplate db){this.db=db;}
  public record ReviewRequest(@Min(1) @Max(5) int rating, @Size(max=500) String comment){}
  @GetMapping public Result<Map<String,Object>> list(@PathVariable long eventId){
    List<Map<String,Object>> rows=db.queryForList("SELECT r.id,r.user_id AS userId,u.username,r.rating,r.comment,r.created_at AS createdAt FROM t_event_review r LEFT JOIN seathold_user.t_user u ON u.id=r.user_id WHERE r.event_id=? ORDER BY r.created_at DESC",eventId);
    Double average=db.queryForObject("SELECT AVG(rating) FROM t_event_review WHERE event_id=?",Double.class,eventId);
    return Result.ok(Map.of("reviews",rows,"average",average==null?0:average,"count",rows.size()));
  }
  @PostMapping public Result<Map<String,Object>> create(@PathVariable long eventId,@RequestHeader("X-User-Id") long uid,@Valid @RequestBody ReviewRequest req){
    Integer eligible=db.queryForObject("SELECT COUNT(*) FROM seathold_order.t_ticket t JOIN seathold_order.t_order o ON o.id=t.order_id WHERE o.user_id=? AND o.event_id=? AND o.status='PAID'",Integer.class,uid,eventId);
    if(eligible==null||eligible==0) throw new BusinessException(ErrorCode.FORBIDDEN,"A paid ticket for this event is required");
    Long orderId=db.queryForObject("SELECT MIN(o.id) FROM seathold_order.t_ticket t JOIN seathold_order.t_order o ON o.id=t.order_id WHERE o.user_id=? AND o.event_id=? AND o.status='PAID'",Long.class,uid,eventId);
    try { db.update("INSERT INTO t_event_review(event_id,user_id,order_id,rating,comment) VALUES (?,?,?,?,?)",eventId,uid,orderId,req.rating(),req.comment()); }
    catch(DuplicateKeyException duplicate) { throw new BusinessException(ErrorCode.INVALID_INPUT,"You already reviewed this event"); }
    return Result.ok(Map.of("saved",true));
  }
  @GetMapping("/mine") public Result<List<Map<String,Object>>> mine(@RequestHeader("X-User-Id") long uid){
    return Result.ok(db.queryForList("SELECT id,event_id AS eventId,rating,comment,created_at AS createdAt FROM t_event_review WHERE user_id=? ORDER BY created_at DESC",uid));
  }
}
