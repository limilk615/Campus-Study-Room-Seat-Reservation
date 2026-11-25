package com.limilk.seatreservation.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 密码工具：数据库里只保存哈希值，不保存明文。
 * 课设规模用 SHA-256 足够；正式项目应换成 BCrypt（带随机盐、可调计算强度）。
 */
public final class PasswordUtil {

    private PasswordUtil() {
    }

    public static String hash(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("当前 JDK 不支持 SHA-256", e);
        }
    }

    public static boolean matches(String raw, String hashed) {
        return hashed != null && hashed.equals(hash(raw));
    }
}
