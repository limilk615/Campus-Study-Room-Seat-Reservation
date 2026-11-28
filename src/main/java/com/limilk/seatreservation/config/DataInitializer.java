package com.limilk.seatreservation.config;

import com.limilk.seatreservation.entity.CreditLog;
import com.limilk.seatreservation.entity.Reservation;
import com.limilk.seatreservation.entity.ReservationStatus;
import com.limilk.seatreservation.entity.Room;
import com.limilk.seatreservation.entity.Seat;
import com.limilk.seatreservation.entity.SeatStatus;
import com.limilk.seatreservation.entity.User;
import com.limilk.seatreservation.repository.CreditLogRepository;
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
 * 初始化 / 补全演示数据：
 * - 首次启动灌入账号、6 层楼的房间与座位、几条今天的预约
 * - 之后每次启动只做"增量补齐"：缺房间建房间，缺标签补标签，缺流水补流水
 * 这样无论数据库是新建的还是老的，重启一次就能对齐到最新结构。
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    /** 图书馆房间规格：名称、类型、楼层、开闭馆、行数、列数、座位前缀、描述 */
    private record RoomSpec(String name, String type, int floor, String open, String close,
                            int rows, int cols, String prefix, String description) {
    }

    private static final List<RoomSpec> SPECS = List.of(
            new RoomSpec("一楼自习室 A", "STUDY", 1, "08:00", "22:00", 6, 5, "A",
                    "开放式自习区，共 30 座，全部带插座"),
            new RoomSpec("二楼阅览室 B", "READING", 2, "09:00", "21:00", 4, 6, "B",
                    "安静阅览区，共 24 座，禁止饮食"),
            new RoomSpec("三楼自习室 C", "STUDY", 3, "08:00", "22:00", 4, 6, "C",
                    "自习区，共 24 座，桌面宽敞"),
            new RoomSpec("四楼阅览室 D", "READING", 4, "09:00", "21:00", 4, 5, "D",
                    "阅览区，共 20 座，报刊可自取"),
            new RoomSpec("五楼自习室 E", "STUDY", 5, "08:00", "22:00", 3, 6, "E",
                    "高楼层安静自习，共 18 座"),
            new RoomSpec("五楼研讨室 F", "SEMINAR", 5, "08:00", "22:00", 2, 4, "F",
                    "小组讨论用，共 8 座，适合 4-8 人围坐"),
            new RoomSpec("六楼研讨室 G", "SEMINAR", 6, "09:00", "21:00", 2, 4, "G",
                    "研讨室，共 8 座，可用于课题讨论"),
            new RoomSpec("六楼研讨室 H", "SEMINAR", 6, "09:00", "21:00", 2, 3, "H",
                    "小研讨室，共 6 座，适合 4-6 人")
    );

    private final UserRepository userRepository;
    private final RoomRepository roomRepository;
    private final SeatRepository seatRepository;
    private final ReservationRepository reservationRepository;
    private final CreditLogRepository creditLogRepository;

    public DataInitializer(UserRepository userRepository,
                           RoomRepository roomRepository,
                           SeatRepository seatRepository,
                           ReservationRepository reservationRepository,
                           CreditLogRepository creditLogRepository) {
        this.userRepository = userRepository;
        this.roomRepository = roomRepository;
        this.seatRepository = seatRepository;
        this.reservationRepository = reservationRepository;
        this.creditLogRepository = creditLogRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        ensurePlaintextPasswords();
        if (userRepository.count() > 0) {
            log.info("检测到已有数据，执行增量补齐");
            ensureRooms();
            backfillTags();
            backfillCreditLogs();
            ensureDemoStudents();
            return;
        }

        log.info("开始初始化演示数据...");

        // ---------- 账号 ----------
        User admin = new User("admin", "管理员", PasswordUtil.hash("admin123"), "ADMIN");
        User zhang = new User("2023001", "张三", PasswordUtil.hash("123456"), "STUDENT");
        User li = new User("2023002", "李四", PasswordUtil.hash("123456"), "STUDENT");
        User wang = new User("2023003", "王五", PasswordUtil.hash("123456"), "STUDENT");
        List<User> users = userRepository.saveAll(List.of(admin, zhang, li, wang));
        // 研讨室要 4 人以上，至少得凑够 4 个学生账号才能演示组队
        ensureDemoStudents();

        // ---------- 房间与座位（6 层楼，5/6 层有研讨室） ----------
        ensureRooms();

        // ---------- 今天的预约（让座位图一打开就有占用状态） ----------
        Room roomA = findRoom("一楼自习室 A");
        Room roomB = findRoom("二楼阅览室 B");
        if (roomA != null && roomB != null) {
            List<Seat> seatsA = seatRepository.findByRoomIdOrderByRowNoAscColNoAsc(roomA.getId());
            List<Seat> seatsB = seatRepository.findByRoomIdOrderByRowNoAscColNoAsc(roomB.getId());

            // 一个座位设为维修中，用来演示"不可预约"状态
            Seat broken = seatsB.get(11); // B-12
            broken.setStatus(SeatStatus.MAINTENANCE);
            broken.setNote("桌面破损，维修中");
            seatRepository.save(broken);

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
        }

        long seatCount = seatRepository.count();
        log.info("初始化完成：用户 {} 个，房间 {} 个，座位 {} 个", users.size(), roomRepository.count(), seatCount);
    }

    /**
     * 增量补齐房间：按 SPECS 逐个检查，库里没有的就建房间 + 建座位。
     * 已经有 A、B 两个房间的老库，跑完会多出 C~H，共 6 层楼。
     */
    private void ensureRooms() {
        int created = 0;
        for (RoomSpec spec : SPECS) {
            Room room = findRoom(spec.name());
            if (room != null) {
                boolean changed = false;
                if (room.getType() == null || room.getType().isBlank()) {
                    room.setType(spec.type());
                    changed = true;
                }
                if (changed) {
                    roomRepository.save(room);
                }
                continue;
            }
            room = new Room(spec.name(), "图书馆", spec.floor(), spec.open(), spec.close());
            room.setRowCount(spec.rows());
            room.setColCount(spec.cols());
            room.setDescription(spec.description());
            room.setType(spec.type());
            room = roomRepository.save(room);
            createSeats(room, spec.prefix(), spec.rows(), spec.cols());
            created++;
            log.info("补齐房间：{}（{} × {}）", spec.name(), spec.rows(), spec.cols());
        }
        if (created > 0) {
            log.info("共补齐 {} 个房间", created);
        }
    }

    private Room findRoom(String name) {
        return roomRepository.findAll().stream()
                .filter(r -> name.equals(r.getName()))
                .findFirst()
                .orElse(null);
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
     * 标签规则（汇报时可以逐条讲）：
     * - 靠窗：每排的第一列和最后一列
     * - 带插座：自习室、研讨室整间都有
     * - 安静区：阅览室整间都算
     */
    private String tagsOf(Room room, int col, int colCount) {
        List<String> tags = new ArrayList<>();
        if (col == 1 || col == colCount) {
            tags.add("WINDOW");
        }
        String type = room.getType() == null ? "STUDY" : room.getType();
        if ("READING".equals(type)) {
            tags.add("QUIET");
        } else {
            tags.add("PLUG");
        }
        return String.join(",", tags);
    }

    /**
     * 演示账号密码迁移为明文存储：老库里历史上存的是 SHA-256 哈希，
     * 这里把已知演示账号的密码重置为明文，保证演示账号可以直接登录。
     */
    private void ensurePlaintextPasswords() {
        resetPassword("admin", "admin123");
        for (String no : List.of("2023001", "2023002", "2023003", "2023004", "2023005", "2023006")) {
            resetPassword(no, "123456");
        }
    }

    private void resetPassword(String studentNo, String plain) {
        userRepository.findByStudentNo(studentNo).ifPresent(u -> {
            u.setPasswordHash(PasswordUtil.hash(plain));
            userRepository.save(u);
        });
    }

    /**
     * 研讨室规则要求 4 人以上，原有演示账号只有 3 个学生凑不齐一桌，
     * 这里补齐 3 个学生账号（密码统一 123456），老库重启也会自动补上。
     */
    private void ensureDemoStudents() {
        String[][] demo = {{"2023004", "赵六"}, {"2023005", "孙七"}, {"2023006", "周八"}};
        int created = 0;
        for (String[] d : demo) {
            if (userRepository.findByStudentNo(d[0]).isPresent()) {
                continue;
            }
            userRepository.save(new User(d[0], d[1], PasswordUtil.hash("123456"), "STUDENT"));
            created++;
        }
        if (created > 0) {
            log.info("补齐演示学生账号：{} 个（2023004 赵六 / 2023005 孙七 / 2023006 周八，密码均 123456）", created);
        }
    }

    /** 老库里座位还没有标签时补一次，避免重启后筛选功能失效 */
    private void backfillTags() {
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
            CreditLog creditLog = new CreditLog(user, delta, after - delta, after, type, reason);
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
}
