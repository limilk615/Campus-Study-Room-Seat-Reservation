package com.limilk.seatreservation.service;

import com.limilk.seatreservation.common.BizException;
import com.limilk.seatreservation.entity.User;
import com.limilk.seatreservation.repository.UserRepository;
import com.limilk.seatreservation.util.PasswordUtil;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Service
public class AuthService {

    private final UserRepository userRepository;

    public AuthService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * 登录校验。任何一步失败都返回同一句提示，避免别人拿它探测学号是否存在。
     */
    public User login(String studentNo, String rawPassword) {
        if (studentNo == null || studentNo.isBlank() || rawPassword == null || rawPassword.isBlank()) {
            throw new BizException(400, "请输入学号和密码");
        }
        User user = userRepository.findByStudentNo(studentNo.trim())
                .orElseThrow(() -> new BizException(401, "学号或密码错误"));

        if (!PasswordUtil.matches(rawPassword, user.getPasswordHash())) {
            throw new BizException(401, "学号或密码错误");
        }
        if (user.getBannedUntil() != null && user.getBannedUntil().isAfter(LocalDateTime.now())) {
            throw new BizException(403, "账号已被限制预约至 "
                    + user.getBannedUntil().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
        }
        return user;
    }
}
