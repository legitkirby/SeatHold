package com.seathold.common;

public enum ErrorCode {
    INVALID_INPUT(40001, "Invalid input"),
    UNAUTHORIZED(40101, "Unauthorized"),
    FORBIDDEN(40301, "Forbidden"),
    NOT_FOUND(40401, "Not found"),
    SEAT_UNAVAILABLE(40901, "One or more seats are no longer available"),
    TICKET_LIMIT_EXCEEDED(40902, "Ticket limit exceeded"),
    ORDER_STATE_INVALID(40903, "Order state does not allow this action"),
    ORDER_EXPIRED(40904, "Order has expired"),
    INSUFFICIENT_BALANCE(40905, "Insufficient balance"),
    TOO_MANY_REQUESTS(42901, "Too many requests"),
    SERVICE_BUSY(50301, "Service busy, please try again");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() { return code; }
    public String getMessage() { return message; }
    public static ErrorCode fromCode(int code) {
        for (ErrorCode e : values()) {
            if (e.code == code) {
                return e;
            }
        }
        return null;
    }
}