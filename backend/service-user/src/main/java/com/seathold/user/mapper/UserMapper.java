package com.seathold.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.seathold.user.entity.User;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;

public interface UserMapper extends BaseMapper<User> {

    @Update("UPDATE t_user SET balance = balance + #{amount} WHERE id = #{id}")
    int addBalance(@Param("id") Long id, @Param("amount") BigDecimal amount);

    // "only if enough money": 1 row changed = success, 0 rows = refused
    @Update("UPDATE t_user SET balance = balance - #{amount} " +
            "WHERE id = #{id} AND balance >= #{amount}")
    int deductBalance(@Param("id") Long id, @Param("amount") BigDecimal amount);
}
