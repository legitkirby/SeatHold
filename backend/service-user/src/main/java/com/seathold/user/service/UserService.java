package com.seathold.user.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.seathold.common.BusinessException;
import com.seathold.common.ErrorCode;
import com.seathold.user.dto.LoginResponse;
import com.seathold.user.entity.User;
import com.seathold.user.mapper.UserMapper;
import com.seathold.user.util.JwtUtil;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import com.seathold.user.dto.UserProfile;

import java.math.BigDecimal;

@Service
public class UserService {

    private final UserMapper userMapper;
    private final BCryptPasswordEncoder encoder;
    private final JwtUtil jwtUtil;

    public UserService(UserMapper userMapper, BCryptPasswordEncoder encoder, JwtUtil jwtUtil) {
        this.userMapper = userMapper;
        this.encoder = encoder;
        this.jwtUtil = jwtUtil;
    }

    public User register(String username, String email, String rawPassword) {
        String name = username == null ? "" : username.trim();
        String mail = email == null ? "" : email.trim().toLowerCase();

        // Give a precise reason instead of relying only on the unique constraints.
        if (userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getUsername, name)) > 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "That username is already taken");
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<User>().eq(User::getEmail, mail)) > 0) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "That email is already registered");
        }

        User u = new User();
        u.setUsername(name);
        u.setEmail(mail);
        u.setPasswordHash(encoder.encode(rawPassword));
        u.setRole("USER");
        u.setStatus("ACTIVE");
        u.setBalance(BigDecimal.ZERO);

        try {
            userMapper.insert(u);
        } catch (DuplicateKeyException e) {
            // A concurrent registration may have slipped past the checks above; the UNIQUE
            // constraints on username and email are the final guard.
            throw new BusinessException(ErrorCode.INVALID_INPUT, "Username or email already registered");
        }

        return u;
    }

    public LoginResponse login(String identifier, String rawPassword) {
        // Accept either the username or the email address.
        String id = identifier == null ? "" : identifier.trim();
        User u = userMapper.selectOne(
                new LambdaQueryWrapper<User>()
                        .eq(User::getUsername, id)
                        .or()
                        .eq(User::getEmail, id.toLowerCase())
        );

        if (u == null || !encoder.matches(rawPassword, u.getPasswordHash())) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Wrong username or password");
        }

        if (!"ACTIVE".equals(u.getStatus())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Account is disabled");
        }

        String token = jwtUtil.create(u.getId(), u.getUsername(), u.getRole());

        return new LoginResponse(token, u.getId(), u.getUsername(), u.getRole());
    }

    private User requireUser(Long id) {
        User u = userMapper.selectById(id);

        if (u == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "User not found");
        }

        return u;
    }

    public UserProfile profile(Long id) {
        User u = requireUser(id);

        return new UserProfile(
                u.getId(),
                u.getUsername(),
                u.getEmail(),
                u.getRole(),
                u.getStatus(),
                u.getBalance()
        );
    }

    public UserProfile topup(Long id, BigDecimal amount) {
        requireUser(id);
        userMapper.addBalance(id, amount);

        return profile(id);
    }

    public UserProfile debit(Long id, BigDecimal amount) {
        requireUser(id);

        if (userMapper.deductBalance(id, amount) == 0) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_BALANCE);
        }

        return profile(id);
    }

    public UserProfile credit(Long id, BigDecimal amount) {
        requireUser(id);
        userMapper.addBalance(id, amount);

        return profile(id);
    }
}