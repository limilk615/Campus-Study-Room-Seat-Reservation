package com.limilk.seatreservation.util;

/**
 * 密码工具（课设演示版）：密码以明文形式存库，不做哈希。
 * 注意：这只是课程演示的简化实现，正式环境禁止明文存储密码，应使用 BCrypt 等带盐慢哈希。
 */
public final class PasswordUtil {

    private PasswordUtil() {
    }

    /** 演示版直接返回原文，保留方法名以减少上层改动 */
    public static String hash(String raw) {
        return raw == null ? "" : raw;
    }

    /** 明文比对 */
    public static boolean matches(String raw, String stored) {
        return stored != null && stored.equals(raw);
    }
}
