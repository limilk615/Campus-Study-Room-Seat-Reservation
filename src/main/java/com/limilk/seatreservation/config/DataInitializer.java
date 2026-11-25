package com.limilk.seatreservation.config;

import com.limilk.seatreservation.entity.Reservation;
import com.limilk.seatreservation.entity.ReservationStatus;
import com.limilk.seatreservation.entity.Room;
import com.limilk.seatreservation.entity.Seat;
import com.limilk.seatreservation.entity.SeatStatus;
import com.limilk.seatreservation.entity.User;
import com.limilk.seatreservation.repository.ReservationRepository;
import com.limilk.seatreservation.repository.RoomRepository;
import com.limilk.seatreservation.repository.SeatRepository;
import com.limilk.seatreservation.repository.UserRepository;
import com.limilk.seatreservation.util.PasswordUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 首次启动时灌入演示数据：账号、阅览室、座位、几条今天的预约。
 * 库里已经有用户数据就跳过，重复重启不会重复插入。
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final UserRepository userRepository;
    private final RoomRepository roomRepository;
    private final SeatRepository seatRepository;
    private final ReservationRepository reservationRepository;
    private final com.limilk.seatreservation.repository.CreditLogRepository creditLogRepository;

    public DataInitializer(UserRepository userRepository,
                           RoomRepository roomRepository,
                           SeatRepository seatRepository,
                           ReservationRepository reservationRepository,
                           com.limilk.seatreservation.repository.CreditLogRepository creditLogRepository) {
        this.userRepository = userRepository;
        this.roomRepository = roomRepository;
        this.seatRepository = seatRepository;
        this.reservationRepository = reservationRepository;
        this.creditLogRepository = creditLogRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (userRepository.count() > 0) {
            log.info("检测到已有数据，跳过初始化");
            backfillTags();
            backfillCreditLogs();
            return;
        }
        log.info("开始初始化演示数据...");

        // ---------- 账号 ----------
        User admin = new User("admin", "管理员", PasswordUtil.hash("admin123"), "ADMIN");
        User zhang = new User("2023001", "张三", PasswordUtil.hash("123456"), "STUDENT");
        User li = new User("2023002", "李四", PasswordUtil.hash("123456"), "STUDENT");
        User wang = new User("2023003", "王五", PasswordUtil.hash("123456"), "STUDENT");
        List<User> users = userRepository.saveAll(List.of(admin, zhang, li, wang));

        // ---------- 阅览室 ----------
        Room roomA = new Room("一楼自习室 A", "图书馆", 1, "08:00", "22:00");
        roomA.setRowCount(6);
        roomA.setColCount(5);
        roomA.setDescription("开放式自习区，共 30 座，全部带插座");

        Room roomB = new Room("二楼阅览室 B", "图书馆", 2, "09:00", "21:00");
        roomB.setRowCount(4);
        roomB.setColCount(6);
        roomB.setDescription("安静阅览区，共 24 座，禁止饮食");

        List<Room> rooms = roomRepository.saveAll(List.of(roomA, roomB));

        // ---------- 座位 ----------
        List<Seat> seatsA = createSeats(roomA, "A", roomA.getRowCount(), roomA.getColCount());
        List<Seat> seatsB = createSeats(roomB, "B", roomB.getRowCount(), roomB.getColCount());

        // 一个座位设为维修中，用来演示"不可预约"状态
        Seat broken = seatsB.get(11); // B-12
        broken.setStatus(SeatStatus.MAINTENANCE);
        broken.setNote("桌面破损，维修中");
        seatRepository.save(broken);

        // ---------- 今天的预约（让座位图一打开就有占用状态） ----------
        LocalDate today = LocalDate.now();
        reservationRepository.saveAll(List.of(
                new Reservation(zhang, seatsA.get(2), today, LocalTime.of(9, 0), LocalTime.of(11, 0)),
                new Reservation(li, seatsA.get(6), today, LocalTime.of(14, 0), LocalTime.of(16, 0))
        ));

        Reservation checkedIn = new Reservation(wang, seatsB.get(1), today,
                LocalTime.of(14, 0), LocalTime.of(16, 0));
        checkedIn.setStatus(ReservationStatus.CHECKED_IN);
        checkedIn.setCheckinAt(java.time.LocalDateTime.now());
        reservationRepository.save(checkedIn);

        log.info("初始化完成：用户 {} 个，阅览室 {} 个，座位 {} 个，预约 3 条",
                users.size(), rooms.size(), seatsA.size() + seatsB.size());
    }

    private List<Seat> createSeats(Room room, String prefix, int rows, int cols) {
        List<Seat> seats = new ArrayList<>(rows * cols);
        int no = 1;
        for (int r = 1; r <= rows; r++) {
            for (int c = 1; c <= cols; c++) {
                Seat seat = new Seat(room, String.format("%s-%02d", prefix, no), r, c);
                seat.setTags(tagsOf(room, c, cols));
                seats.add(seat);
                no++;
            }
        }
        return seatRepository.saveAll(seats);
    }

    /**
     * 标签规则（汇报时可以直接讲这三点）：
     * - 靠窗：每排的第一列和最后一列
     * - 带插座：一楼自习室 A 整层都有
     * - 安静区：二楼阅览室 B 整层都算
     */
    private String tagsOf(Room room, int col, int colCount) {
        List<String> tags = new ArrayList<>();
        if (col == 1 || col == colCount) {
            tags.add("WINDOW");
        }
        if (room.getName().contains("A")) {
            tags.add("PLUG");
        } else {
            tags.add("QUIET");
        }
        return String.join(",", tags);
    }

    /**
     * 补录历史信用分流水：库里在上线前就已经是"违约/迟到取消"的记录，
     * 如果不补，学生的违约记录页会是空的，跟信用分对不上。
     */
    private void backfillCreditLogs() {
        int inserted = 0;
        for (Reservation r : reservationRepository.findAll()) {
            String type = null;
            int delta = 0;
            String reason = null;
            if (r.getStatus() == ReservationStatus.NO_SHOW) {
                type = "NO_SHOW";
                delta = -10;
                reason = "历史违约：超过签到时限未签到";
            } else if (r.getStatus() == ReservationStatus.CANCELLED
                    && r.getCancelReason() != null && r.getCancelReason().contains("扣")) {
                type = "LATE_CANCEL";
                delta = -5;
                reason = "历史记录：临近开始取消";
            }
            if (type == null || creditLogRepository.existsByReservationIdAndType(r.getId(), type)) {
                continue;
            }
            User user = r.getUser();
            int after = user.getCredit();
            com.limilk.seatreservation.entity.CreditLog creditLog =
                    new com.limilk.seatreservation.entity.CreditLog(
                            user, delta, after - delta, after, type, reason);
            creditLog.setReservationId(r.getId());
            creditLog.setSeatCode(r.getSeat().getCode());
            creditLog.setReserveDate(r.getReserveDate());
            creditLogRepository.save(creditLog);
            inserted++;
        }
        if (inserted > 0) {
            log.info("补录历史信用分流水：{} 条", inserted);
        }
    }

    /** 老库里座位还没有标签时补一次，避免重启后筛选功能失效 */    private void backfillTags() {
        List<Seat> all = seatRepository.findAll();
        int fixed = 0;
        for (Seat seat : all) {
            if (seat.getTags() == null || seat.getTags().isBlank()) {
                seat.setTags(tagsOf(seat.getRoom(), seat.getColNo(), seat.getRoom().getColCount()));
                fixed++;
            }
        }
        if (fixed > 0) {
            seatRepository.saveAll(all);
            log.info("补齐座位标签：{} 个", fixed);
        }
    }
}
