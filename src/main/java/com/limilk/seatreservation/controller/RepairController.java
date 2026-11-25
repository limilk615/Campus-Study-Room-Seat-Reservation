package com.limilk.seatreservation.controller;

import com.limilk.seatreservation.common.Result;
import com.limilk.seatreservation.dto.RepairVO;
import com.limilk.seatreservation.service.RepairService;
import com.limilk.seatreservation.util.SessionUtil;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/repairs")
public class RepairController {

    private final RepairService repairService;

    public RepairController(RepairService repairService) {
        this.repairService = repairService;
    }

    /** 上报座位故障 */
    @PostMapping
    public Result<RepairVO> create(@RequestBody Map<String, Object> body, HttpSession session) {
        Long userId = SessionUtil.currentUserId(session);
        Long seatId = body.get("seatId") == null ? null : Long.valueOf(body.get("seatId").toString());
        String content = body.get("content") == null ? null : body.get("content").toString();
        return Result.ok(repairService.create(userId, seatId, content));
    }

    /** 我的报修记录 */
    @GetMapping("/mine")
    public Result<List<RepairVO>> mine(HttpSession session) {
        Long userId = SessionUtil.currentUserId(session);
        return Result.ok(repairService.mine(userId));
    }
}
