package com.limilk.seatreservation.service;

import com.limilk.seatreservation.common.BizException;
import com.limilk.seatreservation.entity.User;
import com.limilk.seatreservation.repository.UserRepository;
import com.limilk.seatreservation.util.SessionUtil;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;

/**
 * 管理端权限校验。
 * 单独抽一个组件而不是写切面，是因为只保护 /api/admin/** 一小块，
 * 直接在每个管理接口开头调一次更直白，出错也好定位。
 */
@Component
public class AdminGuard {

    private final UserRepository userRepository;

    public AdminGuard(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public User require(HttpSession session) {
        Long userId = SessionUtil.currentUserId(session);
        if (userId == null) {
            throw new BizException(401, "请先登录");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BizException(401, "用户不存在，请重新登录"));
        if (!"ADMIN".equals(user.getRole())) {
            throw new BizException(403, "仅管理员可访问该功能");
        }
        return user;
    }
}
