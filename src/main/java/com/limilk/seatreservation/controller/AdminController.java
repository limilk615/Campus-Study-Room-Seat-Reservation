package com.limilk.seatreservation.controller;

import com.limilk.seatreservation.common.BizException;
import com.limilk.seatreservation.common.Result;
import com.limilk.seatreservation.dto.AdminOverviewVO;
import com.limilk.seatreservation.dto.AdminUserVO;
import com.limilk.seatreservation.dto.RepairVO;
import com.limilk.seatreservation.dto.ReservationVO;
import com.limilk.seatreservation.dto.RoomVO;
import com.limilk.seatreservation.dto.SeatVO;
import com.limilk.seatreservation.entity.ReservationStatus;
import com.limilk.seatreservation.entity.Room;
import com.limilk.seatreservation.entity.Seat;
import com.limilk.seatreservation.entity.SeatStatus;
import com.limilk.seatreservation.entity.User;
import com.limilk.seatreservation.repository.CreditLogRepository;
import com.limilk.seatreservation.repository.RepairTicketRepository;
import com.limilk.seatreservation.repository.ReservationRepository;
import com.limilk.seatreservation.repository.RoomRepository;
import com.limilk.seatreservation.repository.SeatRepository;
import com.limilk.seatreservation.repository.UserRepository;
import com.limilk.seatreservation.service.AdminGuard;
import com.limilk.seatreservation.service.CreditService;
import com.limilk.seatreservation.service.RepairService;
import com.limilk.seatreservation.service.ReservationService;
import jakarta.servlet.http.HttpSession;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 管理端接口。所有方法第一步都调 adminGuard.require(session)，
 * 学生就算猜到了 URL 也只会拿到 403。
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final List<ReservationStatus> ACTIVE = List.of(ReservationStatus.BOOKED,
            ReservationStatus.CHECKED_IN, ReservationStatus.AWAY);
    private static final Set<String> ALLOWED_TAGS = Set.of("WINDOW", "PLUG", "QUIET");

    private final AdminGuard adminGuard;
    private final ReservationService reservationService;
    private final RepairService repairService;
    private final CreditService creditService;

    private final ReservationRepository reservationRepository;
    private final SeatRepository seatRepository;
    private final RoomRepository roomRepository;
    private final UserRepository userRepository;
    private final RepairTicketRepository repairTicketRepository;
    private final CreditLogRepository creditLogRepository;

    public AdminController(AdminGuard adminGuard,
                           ReservationService reservationService,
                           RepairService repairService,
                           CreditService creditService,
                           ReservationRepository reservationRepository,
                           SeatRepository seatRepository,
                           RoomRepository roomRepository,
                           UserRepository userRepository,
                           RepairTicketRepository repairTicketRepository,
                           CreditLogRepository creditLogRepository) {
        this.adminGuard = adminGuard;
        this.reservationService = reservationService;
        this.repairService = repairService;
        this.creditService = creditService;
        this.reservationRepository = reservationRepository;
        this.seatRepository = seatRepository;
        this.roomRepository = roomRepository;
        this.userRepository = userRepository;
        this.repairTicketRepository = repairTicketRepository;
        this.creditLogRepository = creditLogRepository;
    }

    // ==================== 概览 ====================

    @GetMapping("/overview")
    public Result<AdminOverviewVO> overview(HttpSession session) {
        adminGuard.require(session);
        LocalDate today = LocalDate.now();
        AdminOverviewVO vo = new AdminOverviewVO();
        vo.todayReservations = reservationRepository.countByReserveDate(today);
        vo.activeReservations = reservationRepository.countByStatusIn(ACTIVE);
        vo.noShowToday = reservationRepository.countByReserveDateAndStatus(today, ReservationStatus.NO_SHOW);
        vo.pendingRepairs = repairTicketRepository.countByStatus("PENDING");
        vo.maintenanceSeats = seatRepository.countByStatus(SeatStatus.MAINTENANCE);
        vo.totalSeats = seatRepository.count();
        vo.studentCount = userRepository.countByRole("STUDENT");
        return Result.ok(vo);
    }

    // ==================== 预约管理 ====================

    @GetMapping("/reservations")
    public Result<List<ReservationVO>> reservations(@RequestParam(required = false) String date,
                                                    @RequestParam(required = false) String status,
                                                    @RequestParam(required = false) String keyword,
                                                    HttpSession session) {
        adminGuard.require(session);
        return Result.ok(reservationService.listForAdmin(date, status, keyword));
    }

    /** 强制取消占用，用于"座位坏了但学生还约着"这类现场问题 */
    @PostMapping("/reservations/{id}/cancel")
    public Result<ReservationVO> cancelReservation(@PathVariable Long id,
                                                   @RequestBody(required = false) Map<String, String> body,
                                                   HttpSession session) {
        adminGuard.require(session);
        String reason = body == null ? null : body.get("reason");
        return Result.ok(reservationService.adminCancel(id, reason));
    }

    // ==================== 座位管理 ====================

    @GetMapping("/seats")
    @Transactional(readOnly = true)
    public Result<List<SeatVO>> seats(@RequestParam(required = false) Long roomId, HttpSession session) {
        adminGuard.require(session);
        List<Seat> seats = roomId == null
                ? seatRepository.findAll()
                : seatRepository.findByRoomIdOrderByRowNoAscColNoAsc(roomId);
        List<SeatVO> list = seats.stream().map(seat -> {
            SeatVO vo = new SeatVO();
            vo.id = seat.getId();
            vo.code = seat.getCode();
            vo.row = seat.getRowNo();
            vo.col = seat.getColNo();
            vo.status = seat.getStatus().name();
            vo.roomName = seat.getRoom().getName();
            vo.note = seat.getNote();
            vo.tags = seat.getTags() == null || seat.getTags().isBlank()
                    ? List.of() : List.of(seat.getTags().split(","));
            return vo;
        }).toList();
        return Result.ok(list);
    }

    /** 座位上/下维修状态 */
    @PostMapping("/seats/{id}/status")
    @Transactional
    public Result<SeatVO> updateSeatStatus(@PathVariable Long id, @RequestBody Map<String, String> body,
                                           HttpSession session) {
        adminGuard.require(session);
        SeatStatus status;
        try {
            status = SeatStatus.valueOf(body.getOrDefault("status", ""));
        } catch (IllegalArgumentException e) {
            throw new BizException(400, "状态只能是 AVAILABLE 或 MAINTENANCE");
        }
        Seat seat = seatRepository.findById(id)
                .orElseThrow(() -> new BizException(404, "座位不存在"));
        seat.setStatus(status);
        if (body.get("note") != null) {
            seat.setNote(body.get("note"));
        } else if (status == SeatStatus.MAINTENANCE) {
            seat.setNote("管理员设为维修中");
        } else {
            seat.setNote(null);
        }
        SeatVO vo = new SeatVO();
        vo.id = seat.getId();
        vo.code = seat.getCode();
        vo.status = seat.getStatus().name();
        vo.roomName = seat.getRoom().getName();
        vo.note = seat.getNote();
        return Result.ok(vo);
    }

    /** 修改座位标签，例如把靠某列的座位标成"靠窗" */
    @PostMapping("/seats/{id}/tags")
    @Transactional
    public Result<SeatVO> updateSeatTags(@PathVariable Long id, @RequestBody Map<String, List<String>> body,
                                         HttpSession session) {
        adminGuard.require(session);
        List<String> tags = body.getOrDefault("tags", List.of());
        for (String tag : tags) {
            if (!ALLOWED_TAGS.contains(tag)) {
                throw new BizException(400, "不支持的标签：" + tag);
            }
        }
        Seat seat = seatRepository.findById(id)
                .orElseThrow(() -> new BizException(404, "座位不存在"));
        seat.setTags(tags.isEmpty() ? null : String.join(",", tags));
        SeatVO vo = new SeatVO();
        vo.id = seat.getId();
        vo.code = seat.getCode();
        vo.status = seat.getStatus().name();
        vo.tags = tags;
        return Result.ok(vo);
    }

    // ==================== 阅览室 ====================

    @GetMapping("/rooms")
    public Result<List<RoomVO>> rooms(HttpSession session) {
        adminGuard.require(session);
        return Result.ok(roomRepository.findAll().stream()
                .map(r -> RoomVO.from(r, (int) seatRepository.countByRoomId(r.getId())))
                .toList());
    }

    /** 临时关闭某个阅览室（装修、活动占用） */
    @PostMapping("/rooms/{id}/enabled")
    @Transactional
    public Result<RoomVO> toggleRoom(@PathVariable Long id, @RequestBody Map<String, Object> body,
                                     HttpSession session) {
        adminGuard.require(session);
        Room room = roomRepository.findById(id)
                .orElseThrow(() -> new BizException(404, "阅览室不存在"));
        Object enabled = body.get("enabled");
        if (enabled == null) {
            throw new BizException(400, "缺少 enabled 参数");
        }
        room.setEnabled(Boolean.parseBoolean(enabled.toString()));
        return Result.ok(RoomVO.from(room, (int) seatRepository.countByRoomId(room.getId())));
    }

    // ==================== 用户与信用分 ====================

    @GetMapping("/users")
    public Result<List<AdminUserVO>> users(HttpSession session) {
        adminGuard.require(session);
        return Result.ok(userRepository.findAllByOrderByStudentNoAsc().stream().map(u -> {
            AdminUserVO vo = new AdminUserVO();
            vo.id = u.getId();
            vo.studentNo = u.getStudentNo();
            vo.name = u.getName();
            vo.role = u.getRole();
            vo.credit = u.getCredit();
            vo.bannedUntil = u.getBannedUntil() == null ? null : u.getBannedUntil().format(DT_FMT);
            vo.noShowCount = creditLogRepository.countByUserIdAndType(u.getId(), CreditService.TYPE_NO_SHOW);
            vo.createdAt = u.getCreatedAt() == null ? null : u.getCreatedAt().format(DATE_FMT);
            return vo;
        }).toList());
    }

    /** 人工加减信用分，必须写原因，会留一条流水 */
    @PostMapping("/users/{id}/credit")
    public Result<AdminUserVO> adjustCredit(@PathVariable Long id, @RequestBody Map<String, Object> body,
                                            HttpSession session) {
        User admin = adminGuard.require(session);
        User user = userRepository.findById(id)
                .orElseThrow(() -> new BizException(404, "用户不存在"));
        Object changeObj = body.get("change");
        if (changeObj == null) {
            throw new BizException(400, "请填写分数变化");
        }
        int change;
        try {
            change = Integer.parseInt(changeObj.toString());
        } catch (NumberFormatException e) {
            throw new BizException(400, "分数必须是整数");
        }
        creditService.adjust(user, change, String.valueOf(body.getOrDefault("reason", "")));
        AdminUserVO vo = new AdminUserVO();
        vo.id = user.getId();
        vo.studentNo = user.getStudentNo();
        vo.name = user.getName();
        vo.role = user.getRole();
        vo.credit = user.getCredit();
        vo.bannedUntil = user.getBannedUntil() == null ? null : user.getBannedUntil().format(DT_FMT);
        vo.noShowCount = creditLogRepository.countByUserIdAndType(user.getId(), CreditService.TYPE_NO_SHOW);
        return Result.ok(vo);
    }

    @GetMapping("/users/{id}/credit-logs")
    public Result<List<com.limilk.seatreservation.dto.CreditLogVO>> creditLogs(@PathVariable Long id,
                                                                               HttpSession session) {
        adminGuard.require(session);
        return Result.ok(creditService.logsOf(id));
    }

    // ==================== 报修工单 ====================

    @GetMapping("/repairs")
    public Result<List<RepairVO>> repairs(HttpSession session) {
        adminGuard.require(session);
        return Result.ok(repairService.listAll());
    }

    @PostMapping("/repairs/{id}/handle")
    public Result<RepairVO> handleRepair(@PathVariable Long id, @RequestBody Map<String, String> body,
                                         HttpSession session) {
        User admin = adminGuard.require(session);
        return Result.ok(repairService.handle(admin, id, body.get("status"), body.get("note")));
    }

    /** 供前端判断当前账号是否为管理员（登录后不必猜） */
    @GetMapping("/ping")
    public Result<String> ping(HttpSession session) {
        return Result.ok("ok：" + adminGuard.require(session).getName());
    }
}
