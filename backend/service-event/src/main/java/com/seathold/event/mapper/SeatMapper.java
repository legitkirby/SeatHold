package com.seathold.event.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.seathold.event.entity.Seat;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface SeatMapper extends BaseMapper<Seat> {

    // 1 row = I got the seat, 0 rows = someone else has it (or it doesn't exist)
    @Update("UPDATE t_seat SET status = 'HELD', hold_ref = #{ref} " +
            "WHERE id = #{id} AND event_id = #{eventId} AND status = 'AVAILABLE'")
    int hold(@Param("id") Long id, @Param("eventId") Long eventId, @Param("ref") String ref);

    @Update("UPDATE t_seat SET status = 'AVAILABLE', hold_ref = NULL " +
            "WHERE hold_ref = #{ref} AND status = 'HELD'")
    int release(@Param("ref") String ref);

    @Update("UPDATE t_seat SET status = 'SOLD' " +
            "WHERE hold_ref = #{ref} AND status = 'HELD'")
    int confirm(@Param("ref") String ref);

    // How many seats of this hold are already SOLD — lets confirm() recognise a replay.
    @org.apache.ibatis.annotations.Select(
            "SELECT COUNT(*) FROM t_seat WHERE hold_ref = #{ref} AND status = 'SOLD'")
    int countSold(@Param("ref") String ref);
}