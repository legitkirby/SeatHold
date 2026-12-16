package com.seathold.user.controller;

import com.seathold.common.Result;
import com.seathold.common.BusinessException;
import com.seathold.common.ErrorCode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;
import java.util.*;

@RestController
@RequestMapping("/api/users/me")
public class EventDiscoveryController {
  private static final List<String> INTERESTS=List.of("Music","Sports","Technology","Theatre","Festivals");
  private final JdbcTemplate db;
  public EventDiscoveryController(JdbcTemplate db){this.db=db;}
  public record AlertRequest(@NotNull Long eventId,@Min(1) @Max(100000) Integer availabilityBelow,@DecimalMin("0.01") BigDecimal maxPrice){}
  public record InterestRequest(List<String> interests){}

  @GetMapping("/alerts") public Result<List<Map<String,Object>>> alerts(@RequestHeader("X-User-Id") long uid){
    return Result.ok(db.queryForList("SELECT a.id,a.event_id AS eventId,a.availability_below AS availabilityBelow,a.max_price AS maxPrice,a.active,e.name FROM t_event_alert a JOIN seathold_event.t_event e ON e.id=a.event_id WHERE a.user_id=? ORDER BY a.created_at DESC",uid));
  }
  @PostMapping("/alerts") public Result<Map<String,Object>> createAlert(@RequestHeader("X-User-Id") long uid,@Valid @RequestBody AlertRequest req){
    if(req.availabilityBelow()==null&&req.maxPrice()==null) throw new BusinessException(ErrorCode.INVALID_INPUT,"Choose a seat availability threshold or maximum price");
    Integer exists=db.queryForObject("SELECT COUNT(*) FROM seathold_event.t_event WHERE id=? AND status='ON_SALE'",Integer.class,req.eventId());
    if(exists==null||exists==0) throw new BusinessException(ErrorCode.NOT_FOUND,"Event is not available");
    db.update("INSERT INTO t_event_alert(user_id,event_id,availability_below,max_price) VALUES(?,?,?,?)",uid,req.eventId(),req.availabilityBelow(),req.maxPrice());
    return Result.ok(Map.of("created",true));
  }
  @PostMapping("/alerts/{id}/disable") public Result<Map<String,Object>> disable(@RequestHeader("X-User-Id") long uid,@PathVariable long id){
    db.update("UPDATE t_event_alert SET active=FALSE WHERE id=? AND user_id=?",id,uid);return Result.ok(Map.of("active",false));
  }
  @GetMapping("/interests") public Result<List<String>> interests(@RequestHeader("X-User-Id") long uid){
    return Result.ok(db.queryForList("SELECT interest FROM t_user_interest WHERE user_id=? ORDER BY interest",String.class,uid));
  }
  @PutMapping("/interests") public Result<List<String>> saveInterests(@RequestHeader("X-User-Id") long uid,@RequestBody InterestRequest req){
    List<String> choices=req.interests()==null?List.of():req.interests().stream().filter(INTERESTS::contains).distinct().toList();
    db.update("DELETE FROM t_user_interest WHERE user_id=?",uid);
    choices.forEach(x->db.update("INSERT INTO t_user_interest(user_id,interest) VALUES(?,?)",uid,x));
    return Result.ok(choices);
  }
  @GetMapping("/recommendations") public Result<List<Map<String,Object>>> recommendations(@RequestHeader("X-User-Id") long uid){
    List<String> interests=db.queryForList("SELECT interest FROM t_user_interest WHERE user_id=?",String.class,uid);
    List<String> favoriteCategories=db.queryForList("SELECT DISTINCT e.category FROM t_favorite f JOIN seathold_event.t_event e ON e.id=f.event_id WHERE f.user_id=?",String.class,uid);
    List<Map<String,Object>> events=db.queryForList("SELECT e.id,e.name,e.venue,e.city,e.category,e.description,e.image_url AS imageUrl,e.start_time AS startTime,e.price,e.rows_count AS rowsCount,e.cols_count AS colsCount,(SELECT COUNT(*) FROM seathold_event.t_seat s WHERE s.event_id=e.id AND s.status='SOLD') AS sold,(SELECT COUNT(*) FROM t_favorite f WHERE f.event_id=e.id) AS favorites FROM seathold_event.t_event e WHERE e.status='ON_SALE' AND e.start_time>NOW() ORDER BY e.start_time LIMIT 100");
    for(Map<String,Object> e:events){String c=String.valueOf(e.get("category"));int score=((Number)e.get("sold")).intValue()+((Number)e.get("favorites")).intValue()*2;String reason="Popular upcoming event";
      String interest=interestFor(c);if(interest!=null&&interests.contains(interest)){score+=100;reason="Because you like "+interest;}
      if(favoriteCategories.contains(c)){score+=40;if(interest==null||!interests.contains(interest))reason="Similar to events you saved";}
      e.put("score",score);e.put("reason",reason);
    }
    events.sort((a,b)->Integer.compare((Integer)b.get("score"),(Integer)a.get("score")));
    return Result.ok(events.stream().limit(8).toList());
  }
  private String interestFor(String category){return switch(category.toLowerCase(Locale.ROOT)){case "concert","live"->"Music";case "football","basketball","tennis","motorsport","esports","boxing","volleyball"->"Sports";case "theatre","comedy","cultural"->"Theatre";case "festival"->"Festivals";case "technology"->"Technology";default->null;};}

  @Scheduled(fixedDelay=60000,initialDelay=10000) public void checkAlerts(){
    List<Map<String,Object>> rows=db.queryForList("SELECT a.id,a.user_id,a.event_id,a.availability_below,a.max_price,e.name,e.price,(SELECT COUNT(*) FROM seathold_event.t_seat s WHERE s.event_id=a.event_id AND s.status='AVAILABLE') AS available FROM t_event_alert a JOIN seathold_event.t_event e ON e.id=a.event_id WHERE a.active=TRUE AND e.status='ON_SALE'");
    for(Map<String,Object> a:rows){long id=((Number)a.get("id")).longValue(),uid=((Number)a.get("user_id")).longValue();Object threshold=a.get("availability_below"),maxPrice=a.get("max_price");
      if(threshold!=null&&((Number)a.get("available")).intValue()<((Number)threshold).intValue()&&db.update("UPDATE t_event_alert SET availability_notified=TRUE WHERE id=? AND availability_notified=FALSE",id)>0)
        db.update("INSERT INTO t_notification(user_id,title,message,type) VALUES(?,?,?,'AVAILABILITY')",uid,"Seats are running low",a.get("name")+" has fewer than "+threshold+" seats remaining.");
      if(maxPrice!=null&&((BigDecimal)a.get("price")).compareTo((BigDecimal)maxPrice)<=0&&db.update("UPDATE t_event_alert SET price_notified=TRUE WHERE id=? AND price_notified=FALSE",id)>0)
        db.update("INSERT INTO t_notification(user_id,title,message,type) VALUES(?,?,?,'PRICE')",uid,"Price alert",a.get("name")+" is now within your price limit.");
    }
  }
}
