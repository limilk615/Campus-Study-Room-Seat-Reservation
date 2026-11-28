package com.limilk.seatreservation.service;

import com.limilk.seatreservation.common.BizException;
import com.limilk.seatreservation.dto.CreditLogVO;
import com.limilk.seatreservation.dto.CreditSummaryVO;
import com.limilk.seatreservation.entity.CreditLog;
import com.limilk.seatreservation.entity.Reservation;
import com.limilk.seatreservation.entity.User;
import com.limilk.seatreservation.repository.CreditLogRepository;
import com.limilk.seatreservation.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 信用分统一入口。
 * 所有加分/扣分都必须走这里，好处是：分数变化和流水记录永远同步，
 * 排查问题时能顺着流水还原"这个学生为什么掉分"。
 */
@Service
public class CreditService {

    private static final Logger log = LoggerFactory.getLogger(CreditService.class);

    /** 信用分低于该值禁止预约 */
    public static final int CREDIT_THRESHOLD = 60;
    /** 触发阈值后禁止预约的天数 */
    public static final int BAN_DAYS = 7;
    /** 信用分上限 */
    public static final int MAX_CREDIT = 100;

    /** 流水类型 */
    public static final String TYPE_CHECKIN_BONUS = "CHECKIN_BONUS";
    public static final String TYPE_NO_SHOW = "NO_SHOW";
    public static final String TYPE_LATE_CANCEL = "LATE_CANCEL";
    public static final String TYPE_ADMIN_ADJUST = "ADMIN_ADJUST";
    public static final String TYPE_REPAIR = "REPAIR";
    /** 研讨室组队人数不足，整队解散 */
    public static final String TYPE_PARTY_FAIL = "PARTY_FAIL";
    /** 封禁期满，自动恢复信用分 */
    public static final String TYPE_BAN_RESTORE = "BAN_RESTORE";

    private final CreditLogRepository creditLogRepository;
    private final UserRepository userRepository;

    public CreditService(CreditLogRepository creditLogRepository, UserRepository userRepository) {
        this.creditLogRepository = creditLogRepository;
        this.userRepository = userRepository;
    }

    /**
     * 改分并落一条流水。
     *
     * @param reservation 关联预约，可为空（管理员调整、报修奖励等）
     */
    @Transactional
    public CreditLog apply(User user, int delta, String type, String reason, Reservation reservation) {
        int before = user.getCredit() == null ? MAX_CREDIT : user.getCredit();
        int after = Math.max(0, Math.min(MAX_CREDIT, before + delta));
        user.setCredit(after);

        // 跌破阈值自动封禁；加回到阈值以上自动解封
        if (after < CREDIT_THRESHOLD && user.getBannedUntil() == null) {
            user.setBannedUntil(LocalDateTime.now().plusDays(BAN_DAYS));
        } else if (after >= CREDIT_THRESHOLD && user.getBannedUntil() != null) {
            user.setBannedUntil(null);
        }

        CreditLog creditLog = new CreditLog(user, after - before, before, after, type, reason);
        if (reservation != null) {
            creditLog.setReservationId(reservation.getId());
            creditLog.setSeatCode(reservation.getSeat().getCode());
            creditLog.setReserveDate(reservation.getReserveDate());
        }
        creditLogRepository.save(creditLog);
        log.info("信用分变更：user={} {} -> {}（{}）", user.getStudentNo(), before, after, reason);
        return creditLog;
    }

    /** 管理员手动加减分，必须给原因 */
    @Transactional
    public CreditLog adjust(User user, int delta, String reason) {
        if (delta == 0) {
            throw new BizException(400, "分数变化不能为 0");
        }
        if (reason == null || reason.isBlank()) {
            throw new BizException(400, "请填写调整原因");
        }
        return apply(user, delta, TYPE_ADMIN_ADJUST, "管理员调整：" + reason.trim(), null);
    }

    /**
     * 封禁期满自动恢复：封禁截止时间已过的，解除封禁并把信用分恢复到阈值（60 分）。
     * 在登录和预约校验前调用，避免用户卡在"封禁已到期但分数仍低于阈值"的状态。
     */
    @Transactional
    public void restoreIfBanExpired(User user) {
        if (user.getBannedUntil() == null) {
            return;
        }
        if (user.getBannedUntil().isAfter(LocalDateTime.now())) {
            return;
        }
        int before = user.getCredit() == null ? 0 : user.getCredit();
        int after = Math.max(before, CREDIT_THRESHOLD);
        user.setCredit(after);
        user.setBannedUntil(null);
        CreditLog creditLog = new CreditLog(user, after - before, before, after,
                TYPE_BAN_RESTORE, "封禁期满，信用分恢复至 " + CREDIT_THRESHOLD + " 分");
        creditLogRepository.save(creditLog);
        log.info("封禁期满自动恢复：user={} {} -> {}", user.getStudentNo(), before, after);
    }

    /** 信用记录页用的汇总：分数、距封禁、违约次数、流水 */
    @Transactional(readOnly = true)
    public CreditSummaryVO summary(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BizException(401, "用户不存在，请重新登录"));
        CreditSummaryVO vo = new CreditSummaryVO();
        vo.credit = user.getCredit();
        vo.threshold = CREDIT_THRESHOLD;
        vo.banDays = BAN_DAYS;
        vo.bannedUntil = user.getBannedUntil() == null
                ? null : user.getBannedUntil().format(DT_FMT);
        vo.pointsToBan = user.getBannedUntil() != null
                ? 0 : Math.max(0, user.getCredit() - CREDIT_THRESHOLD);
        vo.noShowCount = creditLogRepository.countByUserIdAndType(userId, TYPE_NO_SHOW);
        vo.lateCancelCount = creditLogRepository.countByUserIdAndType(userId, TYPE_LATE_CANCEL);
        vo.logs = logsOf(userId);
        return vo;
    }

    @Transactional(readOnly = true)
    public List<CreditLogVO> logsOf(Long userId) {
        return creditLogRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toVO).toList();
    }

    private CreditLogVO toVO(CreditLog c) {
        CreditLogVO vo = new CreditLogVO();
        vo.id = c.getId();
        vo.change = c.getChange();
        vo.beforeScore = c.getBeforeScore();
        vo.afterScore = c.getAfterScore();
        vo.type = c.getType();
        vo.typeText = switch (c.getType() == null ? "" : c.getType()) {
            case TYPE_CHECKIN_BONUS -> "按时签到";
            case TYPE_NO_SHOW -> "未签到违约";
            case TYPE_LATE_CANCEL -> "迟到取消";
            case TYPE_ADMIN_ADJUST -> "管理员调整";
            case TYPE_REPAIR -> "有效报修";
            case TYPE_PARTY_FAIL -> "研讨室人数不足";
            case TYPE_BAN_RESTORE -> "封禁期满恢复";
            default -> c.getType();
        };
        vo.reason = c.getReason();
        vo.seatCode = c.getSeatCode();
        vo.date = c.getReserveDate() == null ? null : c.getReserveDate().toString();
        vo.createdAt = c.getCreatedAt() == null ? null : c.getCreatedAt().format(DT_FMT);
        return vo;
    }

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
}
