package com.limilk.seatreservation.service;

import com.limilk.seatreservation.common.BizException;
import com.limilk.seatreservation.dto.RepairVO;
import com.limilk.seatreservation.entity.RepairTicket;
import com.limilk.seatreservation.entity.Seat;
import com.limilk.seatreservation.entity.SeatStatus;
import com.limilk.seatreservation.entity.User;
import com.limilk.seatreservation.repository.RepairTicketRepository;
import com.limilk.seatreservation.repository.SeatRepository;
import com.limilk.seatreservation.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 报修工单：学生上报 → 管理员受理（座位转维修中）→ 修复完成（座位恢复可用）。
 * 受理和完成都会改座位状态，这样"报修"和"能不能约"是联动的，不是两张互不相干的表。
 */
@Service
public class RepairService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final List<String> OPEN_STATUS = List.of("PENDING", "PROCESSING");

    private final RepairTicketRepository repairTicketRepository;
    private final SeatRepository seatRepository;
    private final UserRepository userRepository;
    private final CreditService creditService;

    public RepairService(RepairTicketRepository repairTicketRepository,
                         SeatRepository seatRepository,
                         UserRepository userRepository,
                         CreditService creditService) {
        this.repairTicketRepository = repairTicketRepository;
        this.seatRepository = seatRepository;
        this.userRepository = userRepository;
        this.creditService = creditService;
    }

    @Transactional
    public RepairVO create(Long userId, Long seatId, String content) {
        if (userId == null) {
            throw new BizException(401, "请先登录");
        }
        if (content == null || content.isBlank() || content.trim().length() < 5) {
            throw new BizException(400, "请描述一下具体问题（至少 5 个字）");
        }
        Seat seat = seatRepository.findById(seatId)
                .orElseThrow(() -> new BizException(404, "座位不存在"));
        if (repairTicketRepository.existsBySeatIdAndStatusIn(seatId, OPEN_STATUS)) {
            throw new BizException(400, "该座位已有待处理的报修，请勿重复提交");
        }
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BizException(401, "用户不存在，请重新登录"));
        RepairTicket ticket = new RepairTicket(user, seat, content.trim());
        repairTicketRepository.save(ticket);
        return toVO(ticket);
    }

    @Transactional(readOnly = true)
    public List<RepairVO> mine(Long userId) {
        return repairTicketRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toVO).toList();
    }

    @Transactional(readOnly = true)
    public List<RepairVO> listAll() {
        return repairTicketRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toVO).toList();
    }

    /**
     * 管理员处理工单。
     * PROCESSING 时把座位转维修中，DONE 时恢复可用并给学生加 2 分奖励有效上报。
     */
    @Transactional
    public RepairVO handle(User admin, Long ticketId, String status, String note) {
        RepairTicket ticket = repairTicketRepository.findById(ticketId)
                .orElseThrow(() -> new BizException(404, "工单不存在"));
        if (!"PROCESSING".equals(status) && !"DONE".equals(status)) {
            throw new BizException(400, "处理结果只能是 PROCESSING 或 DONE");
        }
        if ("DONE".equals(ticket.getStatus())) {
            throw new BizException(400, "该工单已完成");
        }
        if (status.equals(ticket.getStatus())) {
            throw new BizException(400, "工单已经处于该状态，无需重复操作");
        }

        Seat seat = ticket.getSeat();
        ticket.setStatus(status);
        ticket.setHandledBy(admin.getName());
        ticket.setHandledAt(LocalDateTime.now());
        ticket.setHandleNote(note == null || note.isBlank() ? null : note.trim());

        if ("PROCESSING".equals(status)) {
            seat.setStatus(SeatStatus.MAINTENANCE);
            seat.setNote("报修中：" + ticket.getContent());
        } else {
            seat.setStatus(SeatStatus.AVAILABLE);
            seat.setNote("已修复");
            creditService.apply(ticket.getUser(), 2, CreditService.TYPE_REPAIR, "有效故障上报", null);
        }
        return toVO(ticket);
    }

    private RepairVO toVO(RepairTicket t) {
        RepairVO vo = new RepairVO();
        vo.id = t.getId();
        vo.seatId = t.getSeat().getId();
        vo.seatCode = t.getSeat().getCode();
        vo.roomName = t.getSeat().getRoom().getName();
        vo.studentNo = t.getUser().getStudentNo();
        vo.studentName = t.getUser().getName();
        vo.content = t.getContent();
        vo.status = t.getStatus();
        vo.statusText = switch (t.getStatus()) {
            case "PENDING" -> "待处理";
            case "PROCESSING" -> "维修中";
            case "DONE" -> "已完成";
            default -> t.getStatus();
        };
        vo.createdAt = t.getCreatedAt() == null ? null : t.getCreatedAt().format(DT_FMT);
        vo.handledBy = t.getHandledBy();
        vo.handledAt = t.getHandledAt() == null ? null : t.getHandledAt().format(DT_FMT);
        vo.handleNote = t.getHandleNote();
        return vo;
    }
}
