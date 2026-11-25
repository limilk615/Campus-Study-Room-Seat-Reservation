package com.limilk.seatreservation.common;

/**
 * 业务异常。抛它就代表"这次请求在业务上不允许"，由全局异常处理器转成统一返回结构。
 */
public class BizException extends RuntimeException {

    private final int code;

    public BizException(int code, String message) {
        super(message);
        this.code = code;
    }

    public BizException(String message) {
        this(400, message);
    }

    public int getCode() {
        return code;
    }
}
