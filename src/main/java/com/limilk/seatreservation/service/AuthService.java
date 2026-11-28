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
    private final CreditService creditService;

    public AuthService(UserRepository userRepository, CreditService creditService) {
        this.userRepository = userRepository;
        this.creditService = creditService;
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

        // 封禁已到期的，先自动恢复信用分并解除封禁，再做封禁校验
        creditService.restoreIfBanExpired(user);

        if (user.getBannedUntil() != null && user.getBannedUntil().isAfter(LocalDateTime.now())) {
            throw new BizException(403, "账号已被限制预约至 "
                    + user.getBannedUntil().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
        }
        return user;
    }

    /**
     * 学生自助注册。
     * 角色固定为 STUDENT —— 管理员账号只能由管理员在后台/初始化里创建，
     * 否则任何人注册时传个 role=ADMIN 就进后台了。
     */
    public User register(String rawStudentNo, String rawName, String rawPassword) {
        String studentNo = rawStudentNo == null ? "" : rawStudentNo.trim();
        String name = rawName == null ? "" : rawName.trim();
        String password = rawPassword == null ? "" : rawPassword;

        if (studentNo.isEmpty() || name.isEmpty() || password.isEmpty()) {
            throw new BizException(400, "学号、姓名、密码都不能为空");
        }
        if (!studentNo.matches("^[A-Za-z0-9]{4,20}$")) {
            throw new BizException(400, "学号只能是 4-20 位字母或数字");
        }
        if (name.length() < 2 || name.length() > 20) {
            throw new BizException(400, "姓名长度需在 2-20 个字符之间");
        }
        if (password.length() < 6 || password.length() > 32) {
            throw new BizException(400, "密码长度需在 6-32 位之间");
        }
        if (password.equalsIgnoreCase(studentNo)) {
            throw new BizException(400, "密码不能和学号相同，换一个更安全的密码");
        }
        if (userRepository.findByStudentNo(studentNo).isPresent()) {
            throw new BizException(400, "该学号已注册，请直接登录");
        }

        User user = new User(studentNo, name, PasswordUtil.hash(password), "STUDENT");
        user.setCredit(100);
        userRepository.save(user);
        return user;
    }
}
