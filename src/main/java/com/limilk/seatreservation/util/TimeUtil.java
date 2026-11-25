package com.limilk.seatreservation.util;

import com.limilk.seatreservation.common.BizException;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * 时间相关的小工具。时间统一用 "HH:mm" 字符串在前端传，后端转成分钟数比较，
 * 比直接比 LocalTime 更直观（08:30 = 510 分钟）。
 */
public final class TimeUtil {

    public static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    public static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private TimeUtil() {
    }

    public static LocalDate parseDate(String text) {
        try {
            return LocalDate.parse(text.trim(), DATE_FMT);
        } catch (Exception e) {
            throw new BizException(400, "日期格式应为 yyyy-MM-dd");
        }
    }

    public static LocalTime parseTime(String text) {
        try {
            return LocalTime.parse(text.trim(), TIME_FMT);
        } catch (Exception e) {
            throw new BizException(400, "时间格式应为 HH:mm");
        }
    }

    public static int toMinutes(LocalTime time) {
        return time.getHour() * 60 + time.getMinute();
    }

    public static LocalTime toTime(int minutes) {
        return LocalTime.of(minutes / 60, minutes % 60);
    }

    public static String format(LocalTime time) {
        return time.format(TIME_FMT);
    }

    /** 向上取整到 slot 的整数倍，如 09:10 → 09:30 */
    public static int ceilToSlot(int minutes, int slot) {
        return ((minutes + slot - 1) / slot) * slot;
    }

    /** 是否对齐到 slot 的整数倍 */
    public static boolean aligned(int minutes, int slot) {
        return minutes % slot == 0;
    }
}
