package com.limilk.seatreservation.util;

import jakarta.servlet.http.HttpSession;

/**
 * Session 读写的小工具，避免到处写字符串 key。
 */
public final class SessionUtil {

    /** 登录成功后往 Session 里放的用户主键 */
    public static final String USER_ID = "LOGIN_USER_ID";

    private SessionUtil() {
    }

    public static void login(HttpSession session, Long userId) {
        session.setAttribute(USER_ID, userId);
    }

    public static Long currentUserId(HttpSession session) {
        if (session == null) {
            return null;
        }
        Object value = session.getAttribute(USER_ID);
        if (value instanceof Number number) {
            return number.longValue();
        }
        return null;
    }
}
