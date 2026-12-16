package com.seathold.user.controller;

import com.seathold.common.Result;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/users/me")
public class SocialController {
  private final JdbcTemplate db;
  public SocialController(JdbcTemplate db) { this.db = db; }

  @GetMapping("/favorites")
  public Result<List<Map<String,Object>>> favorites(@RequestHeader("X-User-Id") long uid) {
    return Result.ok(db.queryForList("SELECT f.event_id AS eventId, f.created_at AS createdAt, e.name, e.venue, e.city, e.category, e.image_url AS imageUrl, e.start_time AS startTime, e.price FROM t_favorite f LEFT JOIN seathold_event.t_event e ON e.id=f.event_id WHERE f.user_id=? ORDER BY f.created_at DESC", uid));
  }
  @PostMapping("/favorites/{eventId}")
  public Result<Map<String,Object>> addFavorite(@RequestHeader("X-User-Id") long uid, @PathVariable long eventId) {
    Integer exists=db.queryForObject("SELECT COUNT(*) FROM seathold_event.t_event WHERE id=?",Integer.class,eventId);
    if(exists==null||exists==0) throw new IllegalArgumentException("Event not found");
    db.update("INSERT IGNORE INTO t_favorite(user_id,event_id) VALUES (?,?)",uid,eventId);
    return Result.ok(Map.of("eventId",eventId,"favorite",true));
  }
  @DeleteMapping("/favorites/{eventId}")
  public Result<Map<String,Object>> removeFavorite(@RequestHeader("X-User-Id") long uid, @PathVariable long eventId) {
    db.update("DELETE FROM t_favorite WHERE user_id=? AND event_id=?",uid,eventId);
    return Result.ok(Map.of("eventId",eventId,"favorite",false));
  }
  @GetMapping("/notifications")
  public Result<List<Map<String,Object>>> notifications(@RequestHeader("X-User-Id") long uid) {
    return Result.ok(db.queryForList("SELECT id,title,message,type,is_read AS isRead,created_at AS createdAt FROM t_notification WHERE user_id=? ORDER BY created_at DESC LIMIT 100",uid));
  }
  @GetMapping("/notifications/unread-count")
  public Result<Map<String,Object>> unread(@RequestHeader("X-User-Id") long uid) {
    return Result.ok(Map.of("count",db.queryForObject("SELECT COUNT(*) FROM t_notification WHERE user_id=? AND is_read=FALSE",Integer.class,uid)));
  }
  @PostMapping("/notifications/{id}/read")
  public Result<Map<String,Object>> read(@RequestHeader("X-User-Id") long uid,@PathVariable long id) {
    db.update("UPDATE t_notification SET is_read=TRUE WHERE user_id=? AND id=?",uid,id);
    return Result.ok(Map.of("read",true));
  }
  @PostMapping("/notifications/read-all")
  public Result<Map<String,Object>> readAll(@RequestHeader("X-User-Id") long uid) {
    db.update("UPDATE t_notification SET is_read=TRUE WHERE user_id=?",uid);
    return Result.ok(Map.of("read",true));
  }
}
