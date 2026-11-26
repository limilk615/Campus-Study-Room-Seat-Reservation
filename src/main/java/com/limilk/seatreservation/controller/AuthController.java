package com.limilk.seatreservation.controller;

import com.limilk.seatreservation.common.BizException;
import com.limilk.seatreservation.common.Result;
import com.limilk.seatreservation.dto.LoginRequest;
import com.limilk.seatreservation.dto.RegisterRequest;
import com.limilk.seatreservation.dto.UserVO;
import com.limilk.seatreservation.entity.User;
import com.limilk.seatreservation.repository.UserRepository;
import com.limilk.seatreservation.service.AuthService;
import com.limilk.seatreservation.util.SessionUtil;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final UserRepository userRepository;

    public AuthController(AuthService authService, UserRepository userRepository) {
        this.authService = authService;
        this.userRepository = userRepository;
    }

    /** 登录：校验通过后把用户 id 写入 Session */
    @PostMapping("/login")
    public Result<UserVO> login(@RequestBody LoginRequest request, HttpSession session) {
        User user = authService.login(request.studentNo, request.password);
        SessionUtil.login(session, user.getId());
        return Result.ok(UserVO.from(user));
    }

    /** 学生自助注册：注册成功直接登录，省得再输一遍 */
    @PostMapping("/register")
    public Result<UserVO> register(@RequestBody RegisterRequest request, HttpSession session) {
        User user = authService.register(request.studentNo, request.name, request.password);
        SessionUtil.login(session, user.getId());
        return Result.ok(UserVO.from(user));
    }

    /** 当前登录用户，前端用它在刷新页面后恢复登录态 */
    @GetMapping("/me")
    public Result<UserVO> me(HttpSession session) {
        Long userId = SessionUtil.currentUserId(session);
        if (userId == null) {
            throw new BizException(401, "未登录或登录已过期");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BizException(401, "用户不存在，请重新登录"));
        return Result.ok(UserVO.from(user));
    }

    /** 退出登录 */
    @PostMapping("/logout")
    public Result<Void> logout(HttpSession session) {
        session.invalidate();
        return Result.ok();
    }
}
