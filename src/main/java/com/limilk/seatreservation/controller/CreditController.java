package com.limilk.seatreservation.controller;

import com.limilk.seatreservation.common.BizException;
import com.limilk.seatreservation.common.Result;
import com.limilk.seatreservation.dto.CreditSummaryVO;
import com.limilk.seatreservation.service.CreditService;
import com.limilk.seatreservation.util.SessionUtil;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/credit")
public class CreditController {

    private final CreditService creditService;

    public CreditController(CreditService creditService) {
        this.creditService = creditService;
    }

    /** 我的信用分汇总 + 全部流水 */
    @GetMapping("/mine")
    public Result<CreditSummaryVO> mine(HttpSession session) {
        Long userId = SessionUtil.currentUserId(session);
        if (userId == null) {
            throw new BizException(401, "请先登录");
        }
        return Result.ok(creditService.summary(userId));
    }
}
