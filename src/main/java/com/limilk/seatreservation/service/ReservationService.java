package com.limilk.seatreservation.service;

import com.limilk.seatreservation.common.BizException;
import com.limilk.seatreservation.dto.CreateReservationRequest;
import com.limilk.seatreservation.dto.PartyMemberVO;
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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 预约核心业务：建单、取消、签到、超时清理。
 * 规则常量集中放在类顶部，便于汇报时逐条讲；正式项目应抽到配置表里。
 *
 * 研讨室（SEMINAR）走单独的组队流程：
 *   发起人填 3 个以上同行学号 → 每人收到一条 INVITED 记录
 *   → 成员接受后转 BOOKED（才真正占座）→ 开始前 15 分钟结算，不足 4 人整队取消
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

    /** 研讨室最少使用人数（含发起人） */
    private static final int SEMINAR_MIN_PEOPLE = 4;
    /** 研讨室组队至少要提前多少分钟建单（留出成员确认的时间） */
    private static final int SEMINAR_BOOK_AHEAD = 30;
    /** 开始前多少分钟做人数结算 */
    private static final int PARTY_SETTLE_BEFORE = 15;
    /** 人数不足导致组队解散，发起人扣分 */
    private static final int PARTY_FAIL_PENALTY = 5;

    private static final List<ReservationStatus> ACTIVE = List.of(ReservationStatus.BOOKED,
            ReservationStatus.CHECKED_IN, ReservationStatus.AWAY);

    /** 判断冲突时要连"待确认的邀请"一起算，否则同一个人会被两个研讨室重复邀请 */
    private static final List<ReservationStatus> CONFLICT_STATUSES = List.of(ReservationStatus.INVITED,
            ReservationStatus.BOOKED, ReservationStatus.CHECKED_IN, ReservationStatus.AWAY);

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

        // ---- 冲突校验（本人）----
        if (reservationRepository.countUserConflict(userId, date,
                TimeUtil.toTime(start), TimeUtil.toTime(end), CONFLICT_STATUSES) > 0) {
            throw new BizException(1002, "你在该时段已有其他预约");
        }

        // ---- 研讨室：走组队流程 ----
        if (isSeminar(room)) {
            return createSeminarParty(user, seat, room, date, start, end, longToTime(start), request);
        }

        if (reservationRepository.countSeatConflict(seat.getId(), date,
                TimeUtil.toTime(start), TimeUtil.toTime(end), ACTIVE) > 0) {
            throw new BizException(1001, "该座位在该时段已被预约，换一个座位或时段吧");
        }

        Reservation reservation = new Reservation(user, seat, date,
                TimeUtil.toTime(start), TimeUtil.toTime(end));
        reservation.setPartySize(1);
        reservation.setCheckinCode(generateCheckinCode());
        reservationRepository.save(reservation);
        log.info("预约成功：user={} seat={} {} {}-{}", user.getStudentNo(), seat.getCode(),
                date, request.startTime, request.endTime);
        return toVO(reservation, true);
    }

    /**
     * 研讨室组队建单：
     * 1. 人数 >= 4（含自己），且不超过房间座位数
     * 2. 至少提前 30 分钟，给成员留确认时间
     * 3. 整间占用：房间在该时段只要有人用过就算冲突
     * 4. 逐个校验同行学号：存在、是学生、没被封禁、该时段没有别的预约
     * 5. 给每个成员预分配一个座位，生成 INVITED 记录（此刻还不占座）
     */
    private ReservationVO createSeminarParty(User owner, Seat seat, Room room, LocalDate date,
                                             int start, int end, String startText,
                                             CreateReservationRequest request) {
        List<String> memberNos = normalizeMemberNos(request.members);
        int total = memberNos.size() + 1;
        int capacity = room.getRowCount() * room.getColCount();

        if (total < SEMINAR_MIN_PEOPLE) {
            throw new BizException(400, "研讨室需 " + SEMINAR_MIN_PEOPLE + " 人以上使用，现在只有 "
                    + total + " 人，还差 " + (SEMINAR_MIN_PEOPLE - total) + " 位同学");
        }
        if (total > capacity) {
            throw new BizException(400, "该研讨室最多容纳 " + capacity + " 人，请减少同行人数");
        }

        LocalDateTime startAt = LocalDateTime.of(date, TimeUtil.toTime(start));
        if (!LocalDateTime.now().isBefore(startAt.minusMinutes(SEMINAR_BOOK_AHEAD))) {
            throw new BizException(400, "研讨室组队需至少提前 " + SEMINAR_BOOK_AHEAD
                    + " 分钟预约，方便同学确认邀请");
        }

        // 整间占用：研讨室不是"一人一座"，只要这个时段有人约过就整间不可用
        if (reservationRepository.countRoomConflict(room.getId(), date,
                TimeUtil.toTime(start), TimeUtil.toTime(end), CONFLICT_STATUSES) > 0) {
            throw new BizException(1001, "该研讨室在这个时段已被占用，换个时段吧");
        }

        List<User> memberUsers = new ArrayList<>();
        for (String no : memberNos) {
            User m = userRepository.findByStudentNo(no)
                    .orElseThrow(() -> new BizException(404, "学号 " + no + " 不存在，请核对后再添加"));
            if (m.getId().equals(owner.getId())) {
                throw new BizException(400, "不能把自己加进同行名单");
            }
            if (!"STUDENT".equals(m.getRole())) {
                throw new BizException(400, no + " 不是学生账号，无法加入组队");
            }
            checkUserAllowed(m);
            if (reservationRepository.countUserConflict(m.getId(), date,
                    TimeUtil.toTime(start), TimeUtil.toTime(end), CONFLICT_STATUSES) > 0) {
                throw new BizException(1002, m.getName() + "（" + no + "）在该时段已有预约，或已被其他研讨室邀请");
            }
            memberUsers.add(m);
        }

        Reservation master = new Reservation(owner, seat, date,
                TimeUtil.toTime(start), TimeUtil.toTime(end));
        master.setPartySize(total);
        master.setPartySettled(false);
        master.setCheckinCode(generateCheckinCode());
        reservationRepository.save(master);

        // 给成员预分配座位：优先用靠前的空座，避开维修中的座位
        Set<Long> taken = new HashSet<>();
        taken.add(seat.getId());
        for (Reservation r : reservationRepository.findActiveByRoomAndDate(room.getId(), date, CONFLICT_STATUSES)) {
            if (overlaps(r, start, end)) {
                taken.add(r.getSeat().getId());
            }
        }
        List<Seat> seats = seatRepository.findByRoomIdOrderByRowNoAscColNoAsc(room.getId());
        for (User m : memberUsers) {
            Seat free = seats.stream()
                    .filter(s -> !taken.contains(s.getId()) && s.getStatus() != SeatStatus.MAINTENANCE)
                    .findFirst()
                    .orElse(null);
            if (free == null) {
                throw new BizException(400, "该研讨室剩余可用座位不足，无法安排 " + m.getName());
            }
            taken.add(free.getId());
            Reservation child = new Reservation(m, free, date,
                    TimeUtil.toTime(start), TimeUtil.toTime(end));
            child.setMasterId(master.getId());
            child.setPartySize(1);
            child.setStatus(ReservationStatus.INVITED);
            child.setCheckinCode(generateCheckinCode());
            reservationRepository.save(child);
        }

        log.info("研讨室组队预约：owner={} room={} {} {}-{}，共 {} 人，已发出 {} 条邀请",
                owner.getStudentNo(), room.getName(), date, startText, request.endTime, total, memberNos.size());
        return toVO(master, true);
    }

    // ==================== 邀请响应 ====================

    /** 接受邀请：邀请记录从 INVITED 转为 BOOKED，此时才真正占座 */
    @Transactional
    public ReservationVO acceptInvite(Long userId, Long reservationId) {
        Reservation reservation = requireOwned(userId, reservationId);
        if (reservation.getStatus() != ReservationStatus.INVITED) {
            throw new BizException(400, "这条邀请已经处理过了，可能已接受或已失效");
        }
        LocalDateTime startAt = LocalDateTime.of(reservation.getReserveDate(), reservation.getStartTime());
        if (!LocalDateTime.now().isBefore(startAt)) {
            throw new BizException(400, "已过开始时间，邀请自动失效");
        }
        if (reservationRepository.countUserConflict(userId, reservation.getReserveDate(),
                reservation.getStartTime(), reservation.getEndTime(), ACTIVE) > 0) {
            throw new BizException(1002, "你在该时段已有其他预约，无法接受邀请");
        }
        if (reservationRepository.countSeatConflict(reservation.getSeat().getId(), reservation.getReserveDate(),
                reservation.getStartTime(), reservation.getEndTime(), ACTIVE) > 0) {
            throw new BizException(1001, "预分配给你的座位已被占用，请联系发起人重新组队");
        }
        reservation.setStatus(ReservationStatus.BOOKED);
        log.info("接受研讨室邀请：user={} reservation={} seat={}", userId, reservationId,
                reservation.getSeat().getCode());
        return toVO(reservation, false);
    }

    /** 拒绝邀请：不扣分，座位名额让出来，发起人那边会看到"已拒绝" */
    @Transactional
    public ReservationVO rejectInvite(Long userId, Long reservationId) {
        Reservation reservation = requireOwned(userId, reservationId);
        if (reservation.getStatus() != ReservationStatus.INVITED) {
            throw new BizException(400, "这条邀请已经处理过了");
        }
        reservation.setStatus(ReservationStatus.CANCELLED);
        reservation.setCancelledAt(LocalDateTime.now());
        reservation.setCancelReason("拒绝组队邀请，未扣分");
        return toVO(reservation, false);
    }

    // ==================== 我的预约 ====================

    @Transactional(readOnly = true)
    public List<ReservationVO> mine(Long userId) {
        requireUser(userId);
        return reservationRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(r -> toVO(r, true))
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

        // 发起人取消组队 → 成员邀请一并作废，成员不会被记违约
        if (reservation.getMasterId() == null && isParty(reservation)) {
            cancelMembers(reservation.getId(), "发起人取消组队预约，成员邀请一并作废，不扣分");
        }
        return toVO(reservation, true);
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
        return toVO(reservation, true);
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
        return toVO(reservation, true);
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
        return toVO(reservation, true);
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
     * - 组队预约到"开始前 15 分钟"结算：确认人数不足 4 人 → 整队取消并扣发起人 5 分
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

            // ---- 组队结算（只在主预约上做，且只做一次）----
            if (r.getMasterId() == null && r.getStatus() == ReservationStatus.BOOKED && isParty(r)
                    && !Boolean.TRUE.equals(r.getPartySettled())
                    && !now.isBefore(startAt.minusMinutes(PARTY_SETTLE_BEFORE))) {
                long confirmed = 1 + reservationRepository.countByMasterIdAndStatusIn(r.getId(), ACTIVE);
                r.setPartySettled(true);
                if (confirmed < SEMINAR_MIN_PEOPLE) {
                    r.setStatus(ReservationStatus.CANCELLED);
                    r.setCancelledAt(now);
                    r.setCancelReason("研讨室人数不足：已确认 " + confirmed + " 人，需 "
                            + SEMINAR_MIN_PEOPLE + " 人以上，预约自动取消");
                    creditService.apply(r.getUser(), -PARTY_FAIL_PENALTY,
                            CreditService.TYPE_PARTY_FAIL,
                            "研讨室组队人数不足 " + SEMINAR_MIN_PEOPLE + " 人，组队自动解散", r);
                    cancelMembers(r.getId(), "研讨室人数不足，组队预约已解散");
                    log.info("研讨室组队人数不足解散：reservation={} 确认 {} 人", r.getId(), confirmed);
                }
                changed++;
            }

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

        // ---- 一直没确认的邀请：过了开始时间自动失效，不扣受邀人分数 ----
        for (Reservation r : reservationRepository.findByStatusIn(List.of(ReservationStatus.INVITED))) {
            LocalDateTime startAt = LocalDateTime.of(r.getReserveDate(), r.getStartTime());
            if (now.isAfter(startAt)) {
                r.setStatus(ReservationStatus.CANCELLED);
                r.setCancelledAt(now);
                r.setCancelReason("未在开始前确认邀请，邀请自动失效");
                changed++;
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
                .map(r -> toVO(r, false))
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
        if (reservation.getMasterId() == null && isParty(reservation)) {
            cancelMembers(reservation.getId(), "管理员强制取消了主预约，成员邀请一并作废");
        }
        log.info("管理员强制取消预约：id={} seat={}", reservationId, reservation.getSeat().getCode());
        return toVO(reservation, true);
    }

    // ==================== 内部方法 ====================

    private boolean isSeminar(Room room) {
        return "SEMINAR".equals(room.getType());
    }

    private boolean isParty(Reservation r) {
        return r.getPartySize() != null && r.getPartySize() > 1;
    }

    /** 同学号去重、去空格，避免一个人被填两次 */
    private List<String> normalizeMemberNos(List<String> raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) {
            return out;
        }
        for (String s : raw) {
            if (s == null) {
                continue;
            }
            String no = s.trim();
            if (!no.isEmpty() && !out.contains(no)) {
                out.add(no);
            }
        }
        return out;
    }

    /** 判断某条已有预约是否与 [start, end) 有重叠 */
    private boolean overlaps(Reservation r, int start, int end) {
        int rs = TimeUtil.toMinutes(r.getStartTime());
        int re = TimeUtil.toMinutes(r.getEndTime());
        return rs < end && re > start;
    }

    /** 主预约解散时，把名下成员的邀请/预约一并作废 */
    private void cancelMembers(Long masterId, String reason) {
        for (Reservation child : reservationRepository.findByMasterIdOrderByIdAsc(masterId)) {
            if (child.getStatus() == ReservationStatus.INVITED || ACTIVE.contains(child.getStatus())) {
                child.setStatus(ReservationStatus.CANCELLED);
                child.setCancelledAt(LocalDateTime.now());
                child.setCancelReason(reason);
            }
        }
    }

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
        // 封禁已到期的，先自动恢复信用分并解除封禁
        creditService.restoreIfBanExpired(user);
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

    private String longToTime(int minutes) {
        return TimeUtil.format(TimeUtil.toTime(minutes));
    }

    private ReservationVO toVO(Reservation r) {
        return toVO(r, true);
    }

    private ReservationVO toVO(Reservation r, boolean withMembers) {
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

        // ---- 组队相关 ----
        vo.seminar = isSeminar(r.getSeat().getRoom());
        vo.partySize = r.getPartySize() == null ? 1 : r.getPartySize();
        vo.masterId = r.getMasterId();

        boolean invitePending = r.getStatus() == ReservationStatus.INVITED && now.isBefore(startAt);
        vo.canAccept = invitePending;
        vo.canReject = invitePending;

        if (r.getMasterId() != null) {
            // 成员视角：显示是谁邀请我
            reservationRepository.findById(r.getMasterId()).ifPresent(master ->
                    vo.ownerName = master.getUser().getName());
        } else if (withMembers && isParty(r)) {
            // 发起人视角：成员名单 + 确认进度
            List<PartyMemberVO> members = reservationRepository.findByMasterIdOrderByIdAsc(r.getId())
                    .stream().map(this::toMemberVO).toList();
            vo.members = members;
        }
        return vo;
    }

    private PartyMemberVO toMemberVO(Reservation child) {
        PartyMemberVO m = new PartyMemberVO();
        m.reservationId = child.getId();
        m.studentNo = child.getUser().getStudentNo();
        m.studentName = child.getUser().getName();
        m.seatCode = child.getSeat().getCode();
        m.roomName = child.getSeat().getRoom().getName();
        m.status = child.getStatus().name();
        m.statusText = switch (child.getStatus()) {
            case INVITED -> "待确认";
            case BOOKED -> "已确认";
            case CHECKED_IN -> "已签到";
            case AWAY -> "暂离中";
            case CANCELLED -> "已拒绝/已作废";
            case COMPLETED -> "已完成";
            case NO_SHOW -> "违约";
        };
        return m;
    }

    private String statusText(ReservationStatus status) {
        return switch (status) {
            case INVITED -> "待确认邀请";
            case BOOKED -> "已预约";
            case CHECKED_IN -> "使用中";
            case AWAY -> "暂离中";
            case COMPLETED -> "已完成";
            case CANCELLED -> "已取消";
            case NO_SHOW -> "违约";
        };
    }
}
