package com.seathold.order.controller;

import com.seathold.common.Result;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.jdbc.core.JdbcTemplate;
import com.seathold.order.service.OrderService;
import org.springframework.web.bind.annotation.*;
import org.springframework.scheduling.annotation.Scheduled;
import java.util.*;

@RestController @RequestMapping("/api/waitlist")
public class WaitlistController {
  private final JdbcTemplate db;
  private final OrderService orders;
  public WaitlistController(JdbcTemplate db,OrderService orders){this.db=db;this.orders=orders;}
  public record JoinRequest(@NotNull Long eventId,@NotNull Long seatId){}
  @PostMapping public Result<Map<String,Object>> join(@RequestHeader("X-User-Id") long uid,@Valid @RequestBody JoinRequest req){
    Integer valid=db.queryForObject("SELECT COUNT(*) FROM seathold_event.t_seat WHERE id=? AND event_id=? AND status IN ('HELD','SOLD')",Integer.class,req.seatId(),req.eventId());
    if(valid==null||valid==0) throw new IllegalArgumentException("Only held or sold seats can be waitlisted");
    db.update("INSERT INTO t_waitlist(user_id,event_id,seat_id,status) VALUES(?,?,?,'WAITING') ON DUPLICATE KEY UPDATE created_at=IF(status IN ('LEFT','DECLINED','CLAIMED'),NOW(),created_at), status=IF(status IN ('LEFT','DECLINED','CLAIMED'),'WAITING',status), offer_expires_at=IF(status='WAITING',NULL,offer_expires_at)",uid,req.eventId(),req.seatId());
    return Result.ok(Map.of("joined",true));
  }
  @GetMapping public Result<List<Map<String,Object>>> list(@RequestHeader("X-User-Id") long uid){
    advance(uid);
    return Result.ok(db.queryForList("SELECT w.id,w.event_id AS eventId,w.seat_id AS seatId,w.status,w.offer_expires_at AS offerExpiresAt,e.name,(SELECT COUNT(*)+1 FROM t_waitlist x WHERE x.seat_id=w.seat_id AND x.status='WAITING' AND x.id<w.id) AS queuePosition FROM t_waitlist w LEFT JOIN seathold_event.t_event e ON e.id=w.event_id WHERE w.user_id=? AND w.status IN ('WAITING','OFFERED') ORDER BY w.id",uid));
  }
  @GetMapping("/events/{eventId}/queue") public Result<List<Map<String,Object>>> eventQueue(@PathVariable long eventId){
    return Result.ok(db.queryForList("SELECT w.seat_id AS seatId, COUNT(*) AS waiting FROM t_waitlist w WHERE w.event_id=? AND w.status IN ('WAITING','OFFERED','CLAIMING') GROUP BY w.seat_id ORDER BY w.seat_id",eventId));
  }
  @DeleteMapping("/{id}") public Result<Map<String,Object>> leave(@RequestHeader("X-User-Id") long uid,@PathVariable long id){
    db.update("UPDATE t_waitlist SET status='LEFT' WHERE id=? AND user_id=? AND status IN ('WAITING','OFFERED')",id,uid);
    return Result.ok(Map.of("left",true));
  }
  @PostMapping("/{id}/decline") public Result<Map<String,Object>> decline(@RequestHeader("X-User-Id") long uid,@PathVariable long id){
    db.update("UPDATE t_waitlist SET status='DECLINED' WHERE id=? AND user_id=? AND status IN ('OFFERED','WAITING')",id,uid);
    advance(uid);
    return Result.ok(Map.of("declined",true));
  }
  @PostMapping("/{id}/claim") public Result<Object> claim(@RequestHeader("X-User-Id") long uid,@PathVariable long id){
    List<Map<String,Object>> rows=db.queryForList("SELECT event_id,seat_id FROM t_waitlist WHERE id=? AND user_id=? AND status='OFFERED' AND offer_expires_at>NOW()",id,uid);
    if(rows.isEmpty()) throw new IllegalArgumentException("This seat offer has expired");
    Map<String,Object> row=rows.get(0);
    long event=((Number)row.get("event_id")).longValue(), seat=((Number)row.get("seat_id")).longValue();
    // The existing atomic seat hold is the final authority; only one claimant can win.
    int won=db.update("UPDATE t_waitlist SET status='CLAIMING' WHERE id=? AND user_id=? AND status='OFFERED' AND offer_expires_at>NOW()",id,uid);
    if(won==0) throw new IllegalArgumentException("This seat offer has expired");
    Object order;
    try { order=orders.hold(uid,event,List.of(seat)); db.update("UPDATE t_waitlist SET status='CLAIMED' WHERE id=?",id); }
    catch(RuntimeException e){db.update("UPDATE t_waitlist SET status='WAITING',offer_expires_at=NULL WHERE id=? AND status='CLAIMING'",id);advance(uid);throw e;}
    return Result.ok(order);
  }
  @Scheduled(fixedDelay=5000) public void scheduledAdvance(){ advance(0); }
  private void advance(long uid){
    db.update("UPDATE t_waitlist SET status='WAITING',offer_expires_at=NULL WHERE status='OFFERED' AND offer_expires_at<NOW()");
    // Atomically offer an available seat to the oldest active waiter. Concurrent pollers use the conditional status update as the claim.
    List<Map<String,Object>> candidates=db.queryForList("SELECT w.id,w.user_id,w.event_id,w.seat_id FROM t_waitlist w JOIN seathold_event.t_seat s ON s.id=w.seat_id AND s.status='AVAILABLE' WHERE w.status='WAITING' AND NOT EXISTS (SELECT 1 FROM t_waitlist earlier WHERE earlier.seat_id=w.seat_id AND earlier.status IN ('WAITING','OFFERED','CLAIMING') AND earlier.id<w.id) ORDER BY w.id LIMIT 100");
    for(Map<String,Object> c:candidates){ long wid=((Number)c.get("id")).longValue(); long owner=((Number)c.get("user_id")).longValue();
      int changed=db.update("UPDATE t_waitlist SET status='OFFERED',offer_expires_at=DATE_ADD(NOW(),INTERVAL 2 MINUTE) WHERE id=? AND status='WAITING'",wid);
      if(changed>0){db.update("INSERT INTO seathold_user.t_notification(user_id,title,message,type) VALUES(?,?,?,'WAITLIST')",owner,"Seat available","A seat you wanted is available for two minutes.");}
    }
  }
}
