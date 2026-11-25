package com.limilk.seatreservation.service;

import com.limilk.seatreservation.common.BizException;
import com.limilk.seatreservation.dto.CreateReservationRequest;
import com.limilk.seatreservation.dto.ReservationVO;
import com.limilk.seatreservation.entity.Reservation;
import com.limilk.seatreservation.entity.ReservationStatus;
import com.limilk.seatreservation.entity.Room;
import com.limilk.seatreservation.entity.Seat;
import com.limilk.seatreservation.entity.SeatStatus;
import com.limilk.seatreservation.entity.User;
import com.limilk.seatreservation.repository.ReservationRepository;
import com.limilk.seatreservation.repository.SeatRepository;
import com.limilk.seatreservation.repository.UserRepository;
import com.limilk.seatreservation.util.TimeUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 预约核心业务：建单、取消、签到、超时清理。
 * 规则常量集中放在类顶部，便于汇报时逐条讲；正式项目应抽到配置表里。
 */
@Service
public class ReservationService {

    private static final Logger log = LoggerFactory.getLogger(ReservationService.class);

    /** 单次最长预约时长（小时） */
    private static final int MAX_HOURS = 4;
    /** 每人每天最多预约次数 */
    private static final int MAX_DAILY = 3;
    /** 最多可提前预约天数 */
    private static final int ADVANCE_DAYS = 3;
    /** 开始后多少分钟内必须签到 */
    private static final int CHECKIN_GRACE = 15;
    /** 开始前多少分钟可以签到 */
    private static final int CHECKIN_EARLY = 15;
    /** 开始前多少分钟取消不扣分 */
    private static final int CANCEL_DEADLINE = 30;
    /** 未签到扣分 */
    private static final int NO_SHOW_PENALTY = 10;
    /** 临近开始才取消扣分 */
    private static final int LATE_CANCEL_PENALTY = 5;
    /** 按时签到加分 */
    private static final int CHECKIN_BONUS = 1;
    /** 信用分低于该值禁止预约（统一定义在 CreditService，避免两处规则不一致） */
    private static final int CREDIT_THRESHOLD = CreditService.CREDIT_THRESHOLD;
    /** 触发阈值后禁止预约的天数 */
    private static final int BAN_DAYS = CreditService.BAN_DAYS;

    private static final List<ReservationStatus> ACTIVE = List.of(ReservationStatus.BOOKED,
            ReservationStatus.CHECKED_IN, ReservationStatus.AWAY);

    /** 暂离保留时长（分钟） */
    private static final int AWAY_MINUTES = 30;

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final UserRepository userRepository;
    private final SeatRepository seatRepository;
    private final ReservationRepository reservationRepository;
    private final CreditService creditService;

    public ReservationService(UserRepository userRepository,
                              SeatRepository seatRepository,
                              ReservationRepository reservationRepository,
                              CreditService creditService) {
        this.userRepository = userRepository;
        this.seatRepository = seatRepository;
        this.reservationRepository = reservationRepository;
        this.creditService = creditService;
    }

    // ==================== 建单 ====================

    @Transactional
    public ReservationVO create(Long userId, CreateReservationRequest request) {
        User user = requireUser(userId);
        checkUserAllowed(user);

        if (request == null || request.seatId == null) {
            throw new BizException(400, "请先选择座位");
        }
        Seat seat = seatRepository.findById(request.seatId)
                .orElseThrow(() -> new BizException(404, "座位不存在"));
        if (seat.getStatus() == SeatStatus.MAINTENANCE) {
            throw new BizException(400, "该座位维修中，暂不可预约");
        }
        Room room = seat.getRoom();
        if (Boolean.FALSE.equals(room.getEnabled())) {
            throw new BizException(400, "该阅览室暂未开放");
        }

        // ---- 日期与时段 ----
        if (request.date == null || request.date.isBlank()
                || request.startTime == null || request.startTime.isBlank()
                || request.endTime == null || request.endTime.isBlank()) {
            throw new BizException(400, "请选择预约日期和时段");
        }
        LocalDate date = TimeUtil.parseDate(request.date);
        LocalDate today = LocalDate.now();
        if (date.isBefore(today)) {
            throw new BizException(400, "不能预约过去的日期");
        }
        if (date.isAfter(today.plusDays(ADVANCE_DAYS))) {
            throw new BizException(400, "最多只能提前 " + ADVANCE_DAYS + " 天预约");
        }

        int start = TimeUtil.toMinutes(TimeUtil.parseTime(request.startTime));
        int end = TimeUtil.toMinutes(TimeUtil.parseTime(request.endTime));
        int open = TimeUtil.toMinutes(TimeUtil.parseTime(room.getOpenTime()));
        int close = TimeUtil.toMinutes(TimeUtil.parseTime(room.getCloseTime()));
        int slot = room.getSlotMinutes();

        if (start >= end) {
            throw new BizException(400, "结束时间必须晚于开始时间");
        }
        if (start < open || end > close) {
            throw new BizException(400, "预约时段需在开放时间 " + room.getOpenTime() + " - " + room.getCloseTime() + " 内");
        }
        if (!TimeUtil.aligned(start, slot) || !TimeUtil.aligned(end, slot)) {
            throw new BizException(400, "时间需按 " + slot + " 分钟粒度选择");
        }
        if (end - start > MAX_HOURS * 60) {
            throw new BizException(400, "单次最长只能预约 " + MAX_HOURS + " 小时");
        }
        if (date.equals(today)) {
            int nowMin = TimeUtil.toMinutes(LocalTime.now());
            if (start <= nowMin) {
                throw new BizException(400, "该时段已经开始，请选择更晚的时间");
            }
        }

        // ---- 次数上限 ----
        long todayCount = reservationRepository.countByUserIdAndReserveDateAndStatusNot(
                userId, date, ReservationStatus.CANCELLED);
        if (todayCount >= MAX_DAILY) {
            throw new BizException(400, "每天最多预约 " + MAX_DAILY + " 次，今天已达上限");
        }

        // ---- 冲突校验 ----
        if (reservationRepository.countSeatConflict(seat.getId(), date,
                TimeUtil.toTime(start), TimeUtil.toTime(end), ACTIVE) > 0) {
            throw new BizException(1001, "该座位在该时段已被预约，换一个座位或时段吧");
        }
        if (reservationRepository.countUserConflict(userId, date,
                TimeUtil.toTime(start), TimeUtil.toTime(end), ACTIVE) > 0) {
            throw new BizException(1002, "你在该时段已有其他座位的预约");
        }

        Reservation reservation = new Reservation(user, seat, date,
                TimeUtil.toTime(start), TimeUtil.toTime(end));
        reservation.setCheckinCode(generateCheckinCode());
        reservationRepository.save(reservation);
        log.info("预约成功：user={} seat={} {} {}-{}", user.getStudentNo(), seat.getCode(),
                date, request.startTime, request.endTime);
        return toVO(reservation);
    }

    // ==================== 我的预约 ====================

    @Transactional(readOnly = true)
    public List<ReservationVO> mine(Long userId) {
        requireUser(userId);
        return reservationRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toVO)
                .toList();
    }

    // ==================== 取消 ====================

    @Transactional
    public ReservationVO cancel(Long userId, Long reservationId) {
        Reservation reservation = requireOwned(userId, reservationId);
        if (!ACTIVE.contains(reservation.getStatus())) {
            throw new BizException(400, "该预约当前状态无法取消");
        }

        LocalDateTime startAt = LocalDateTime.of(reservation.getReserveDate(), reservation.getStartTime());
        boolean freeCancel = LocalDateTime.now().isBefore(startAt.minusMinutes(CANCEL_DEADLINE));

        if (reservation.getStatus() == ReservationStatus.CHECKED_IN
                || reservation.getStatus() == ReservationStatus.AWAY) {
            reservation.setCancelReason("提前释放座位，不扣分");
        } else if (freeCancel) {
            reservation.setCancelReason("按时取消，未扣分");
        } else {
            reservation.setCancelReason("距离开始不足 " + CANCEL_DEADLINE + " 分钟取消，扣 "
                    + LATE_CANCEL_PENALTY + " 分");
            creditService.apply(reservation.getUser(), -LATE_CANCEL_PENALTY,
                    CreditService.TYPE_LATE_CANCEL,
                    "距离开始不足 " + CANCEL_DEADLINE + " 分钟取消", reservation);
        }

        reservation.setStatus(ReservationStatus.CANCELLED);
        reservation.setCancelledAt(LocalDateTime.now());
        return toVO(reservation);
    }

    // ==================== 签到 ====================

    /**
     * 签到。注意该方法的 noRollbackFor：超时未签到时要把"违约"落库，
     * 所以抛业务异常不能让事务回滚。
     */
    @Transactional(noRollbackFor = BizException.class)
    public ReservationVO checkin(Long userId, Long reservationId) {
        Reservation reservation = requireOwned(userId, reservationId);
        if (reservation.getStatus() != ReservationStatus.BOOKED) {
            throw new BizException(400, "该预约当前状态无法签到");
        }

        LocalDateTime startAt = LocalDateTime.of(reservation.getReserveDate(), reservation.getStartTime());
        LocalDateTime now = LocalDateTime.now();

        if (now.isBefore(startAt.minusMinutes(CHECKIN_EARLY))) {
            throw new BizException(400, "还未到签到时间，开始前 " + CHECKIN_EARLY + " 分钟才能签到");
        }
        if (now.isAfter(startAt.plusMinutes(CHECKIN_GRACE))) {
            // 超时：标记违约，座位自动释放
            reservation.setStatus(ReservationStatus.NO_SHOW);
            creditService.apply(reservation.getUser(), -NO_SHOW_PENALTY,
                    CreditService.TYPE_NO_SHOW,
                    "超过签到时限（开始后 " + CHECKIN_GRACE + " 分钟）未签到", reservation);
            throw new BizException(1003, "已超过签到时间（开始后 " + CHECKIN_GRACE + " 分钟内需签到），座位已释放并扣 "
                    + NO_SHOW_PENALTY + " 分");
        }

        reservation.setStatus(ReservationStatus.CHECKED_IN);
        reservation.setCheckinAt(now);
        reservation.setAwayUntil(null);
        creditService.apply(reservation.getUser(), CHECKIN_BONUS,
                CreditService.TYPE_CHECKIN_BONUS, "按时签到", reservation);
        return toVO(reservation);
    }

    /**
     * 扫码签到：前端二维码里放的是签到码，扫码方（演示里由页面自己模拟）
     * 拿签到码调这个接口，后续校验和手动签到完全一致。
     */
    @Transactional(noRollbackFor = BizException.class)
    public ReservationVO checkinByCode(Long userId, String code) {
        if (code == null || code.isBlank()) {
            throw new BizException(400, "签到码不能为空");
        }
        Reservation reservation = reservationRepository.findByCheckinCode(code.trim().toUpperCase())
                .orElseThrow(() -> new BizException(404, "签到码无效，请重新生成"));
        if (!reservation.getUser().getId().equals(userId)) {
            throw new BizException(403, "这个签到码不属于你的预约");
        }
        return checkin(userId, reservation.getId());
    }

    // ==================== 暂离与返回 ====================

    /** 暂离：座位继续保留 AWAY_MINUTES 分钟，超时未归自动释放 */
    @Transactional
    public ReservationVO away(Long userId, Long reservationId) {
        Reservation reservation = requireOwned(userId, reservationId);
        if (reservation.getStatus() == ReservationStatus.AWAY) {
            throw new BizException(400, "已经处于暂离状态，回来后再操作吧");
        }
        if (reservation.getStatus() != ReservationStatus.CHECKED_IN) {
            throw new BizException(400, "只有使用中的预约才能暂离");
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime endAt = LocalDateTime.of(reservation.getReserveDate(), reservation.getEndTime());
        if (!now.isBefore(endAt)) {
            throw new BizException(400, "本次预约已结束，无法暂离");
        }
        // 别把暂离时间拖到预约结束之后，取两者较早的一个
        LocalDateTime awayUntil = now.plusMinutes(AWAY_MINUTES);
        reservation.setStatus(ReservationStatus.AWAY);
        reservation.setAwayUntil(awayUntil.isAfter(endAt) ? endAt : awayUntil);
        return toVO(reservation);
    }

    /** 返回座位：暂离期间回到座位，恢复使用中 */
    @Transactional
    public ReservationVO backToSeat(Long userId, Long reservationId) {
        Reservation reservation = requireOwned(userId, reservationId);
        if (reservation.getStatus() != ReservationStatus.AWAY) {
            throw new BizException(400, "当前不在暂离状态");
        }
        if (reservation.getAwayUntil() != null && LocalDateTime.now().isAfter(reservation.getAwayUntil())) {
            throw new BizException(400, "暂离已超时，座位已被释放，请重新预约");
        }
        reservation.setStatus(ReservationStatus.CHECKED_IN);
        reservation.setAwayUntil(null);
        return toVO(reservation);
    }

    /** 取签到码（二维码内容）：只有待签到的预约才需要 */
    @Transactional
    public String getCheckinCode(Long userId, Long reservationId) {
        Reservation reservation = requireOwned(userId, reservationId);
        if (reservation.getStatus() != ReservationStatus.BOOKED) {
            throw new BizException(400, "该预约当前状态不需要签到");
        }
        if (reservation.getCheckinCode() == null) {
            reservation.setCheckinCode(generateCheckinCode());
        }
        return reservation.getCheckinCode();
    }

    // ==================== 超时清理 ====================

    /**
     * 扫描所有未结束的预约：
     * - 已预约但超过签到时限 → 违约，扣分，座位释放
     * - 已签到但已过结束时间 → 完成
     * 由控制器在每次业务请求前调用，避免引入定时任务（课设规模够用）。
     */
    @Transactional
    public int expireOverdue() {
        LocalDateTime now = LocalDateTime.now();
        int changed = 0;
        for (Reservation r : reservationRepository.findByStatusIn(ACTIVE)) {
            LocalDateTime startAt = LocalDateTime.of(r.getReserveDate(), r.getStartTime());
            LocalDateTime endAt = LocalDateTime.of(r.getReserveDate(), r.getEndTime());

            if (r.getStatus() == ReservationStatus.BOOKED) {
                if (now.isAfter(endAt)) {
                    // 整段时间都没来，按未签到处理
                    r.setStatus(ReservationStatus.NO_SHOW);
                    creditService.apply(r.getUser(), -NO_SHOW_PENALTY, CreditService.TYPE_NO_SHOW,
                            "预约时段结束仍未签到", r);
                    changed++;
                } else if (now.isAfter(startAt.plusMinutes(CHECKIN_GRACE))) {
                    r.setStatus(ReservationStatus.NO_SHOW);
                    creditService.apply(r.getUser(), -NO_SHOW_PENALTY, CreditService.TYPE_NO_SHOW,
                            "超过签到时限（开始后 " + CHECKIN_GRACE + " 分钟）未签到", r);
                    changed++;
                }
            } else if (r.getStatus() == ReservationStatus.CHECKED_IN && now.isAfter(endAt)) {
                r.setStatus(ReservationStatus.COMPLETED);
                changed++;
            } else if (r.getStatus() == ReservationStatus.AWAY) {
                // 暂离超时未归，或者直接到了预约结束时间 → 释放座位
                if (now.isAfter(endAt)
                        || (r.getAwayUntil() != null && now.isAfter(r.getAwayUntil()))) {
                    r.setStatus(ReservationStatus.COMPLETED);
                    changed++;
                }
            }
        }
        if (changed > 0) {
            log.info("超时清理：处理 {} 条预约", changed);
        }
        return changed;
    }

    // ==================== 管理端 ====================

    /**
     * 全量预约列表。
     * 数据量在课设规模内，直接在内存里过滤，省掉一堆动态 SQL，逻辑也更直观。
     */
    @Transactional(readOnly = true)
    public List<ReservationVO> listForAdmin(String date, String status, String keyword) {
        String kw = keyword == null ? "" : keyword.trim().toLowerCase();
        return reservationRepository.findAllByOrderByReserveDateDescStartTimeAsc().stream()
                .filter(r -> date == null || date.isBlank()
                        || r.getReserveDate().format(TimeUtil.DATE_FMT).equals(date))
                .filter(r -> status == null || status.isBlank() || r.getStatus().name().equals(status))
                .filter(r -> kw.isEmpty()
                        || r.getSeat().getCode().toLowerCase().contains(kw)
                        || r.getUser().getStudentNo().toLowerCase().contains(kw)
                        || r.getUser().getName().toLowerCase().contains(kw))
                .map(this::toVO)
                .toList();
    }

    /** 管理员强制取消：不扣学生信用分，原因写进记录，方便事后解释 */
    @Transactional
    public ReservationVO adminCancel(Long reservationId, String reason) {
        Reservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new BizException(404, "预约记录不存在"));
        if (!ACTIVE.contains(reservation.getStatus())) {
            throw new BizException(400, "该预约已结束或被取消，无需再处理");
        }
        reservation.setStatus(ReservationStatus.CANCELLED);
        reservation.setCancelledAt(LocalDateTime.now());
        reservation.setCancelReason(reason == null || reason.isBlank()
                ? "管理员强制取消" : "管理员强制取消：" + reason.trim());
        log.info("管理员强制取消预约：id={} seat={}", reservationId, reservation.getSeat().getCode());
        return toVO(reservation);
    }

    // ==================== 内部方法 ====================

    private User requireUser(Long userId) {
        if (userId == null) {
            throw new BizException(401, "请先登录");
        }
        return userRepository.findById(userId)
                .orElseThrow(() -> new BizException(401, "用户不存在，请重新登录"));
    }

    private Reservation requireOwned(Long userId, Long reservationId) {
        requireUser(userId);
        Reservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new BizException(404, "预约记录不存在"));
        if (!reservation.getUser().getId().equals(userId)) {
            throw new BizException(403, "只能操作自己的预约");
        }
        return reservation;
    }

    private void checkUserAllowed(User user) {
        if (user.getBannedUntil() != null && user.getBannedUntil().isAfter(LocalDateTime.now())) {
            throw new BizException(403, "账号被限制预约至 " + user.getBannedUntil().format(DT_FMT));
        }
        if (user.getCredit() < CREDIT_THRESHOLD) {
            throw new BizException(403, "信用分低于 " + CREDIT_THRESHOLD + " 分，暂不能预约");
        }
    }

    /** 生成签到码：SR + 10 位随机串，全局唯一，二维码里放的就是它 */
    private String generateCheckinCode() {
        return "SR" + java.util.UUID.randomUUID().toString().replace("-", "")
                .substring(0, 10).toUpperCase();
    }

    private ReservationVO toVO(Reservation r) {
        ReservationVO vo = new ReservationVO();
        vo.id = r.getId();
        vo.seatId = r.getSeat().getId();
        vo.seatCode = r.getSeat().getCode();
        vo.roomId = r.getSeat().getRoom().getId();
        vo.roomName = r.getSeat().getRoom().getName();
        vo.date = r.getReserveDate().format(TimeUtil.DATE_FMT);
        vo.start = TimeUtil.format(r.getStartTime());
        vo.end = TimeUtil.format(r.getEndTime());
        vo.studentNo = r.getUser().getStudentNo();
        vo.studentName = r.getUser().getName();
        vo.credit = r.getUser().getCredit();
        vo.status = r.getStatus().name();
        vo.statusText = statusText(r.getStatus());
        vo.checkinAt = r.getCheckinAt() == null ? null : r.getCheckinAt().format(DT_FMT);
        vo.createdAt = r.getCreatedAt() == null ? null : r.getCreatedAt().format(DT_FMT);
        vo.awayUntil = r.getAwayUntil() == null ? null : r.getAwayUntil().format(DT_FMT);
        vo.awayLeftMinutes = null;
        if (r.getStatus() == ReservationStatus.AWAY && r.getAwayUntil() != null
                && r.getAwayUntil().isAfter(LocalDateTime.now())) {
            vo.awayLeftMinutes = (int) java.time.Duration.between(LocalDateTime.now(), r.getAwayUntil()).toMinutes();
        }

        LocalDateTime startAt = LocalDateTime.of(r.getReserveDate(), r.getStartTime());
        LocalDateTime now = LocalDateTime.now();
        vo.canCheckin = r.getStatus() == ReservationStatus.BOOKED
                && !now.isBefore(startAt.minusMinutes(CHECKIN_EARLY))
                && !now.isAfter(startAt.plusMinutes(CHECKIN_GRACE));
        vo.canCancel = ACTIVE.contains(r.getStatus());
        vo.canAway = r.getStatus() == ReservationStatus.CHECKED_IN
                && now.isBefore(LocalDateTime.of(r.getReserveDate(), r.getEndTime()));
        vo.canBack = r.getStatus() == ReservationStatus.AWAY;
        return vo;
    }

    private String statusText(ReservationStatus status) {
        return switch (status) {
            case BOOKED -> "已预约";
            case CHECKED_IN -> "使用中";
            case AWAY -> "暂离中";
            case COMPLETED -> "已完成";
            case CANCELLED -> "已取消";
            case NO_SHOW -> "违约";
        };
    }
}
