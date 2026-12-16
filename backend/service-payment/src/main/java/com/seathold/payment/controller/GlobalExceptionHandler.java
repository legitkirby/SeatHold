package com.seathold.payment.controller;

import com.seathold.common.BusinessException;
import com.seathold.common.ErrorCode;
import com.seathold.common.Result;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusiness(BusinessException e) {
        return Result.fail(e.getErrorCode().getCode(), e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValidation(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(f -> f.getField() + " " + f.getDefaultMessage())
                .orElse("Invalid input");
        return Result.fail(ErrorCode.INVALID_INPUT.getCode(), msg);
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleOther(Exception e) {
        return Result.fail(50000, "Internal error");
    }
    @ExceptionHandler(org.springframework.web.bind.MissingRequestHeaderException.class)
    public Result<Void> handleMissingHeader(org.springframework.web.bind.MissingRequestHeaderException e) {
        return Result.fail(ErrorCode.UNAUTHORIZED);
    }
    private static final org.slf4j.Logger log =
            org.slf4j.LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(feign.FeignException.class)
    public Result<Void> handleFeign(feign.FeignException e) {
        log.error("Feign call failed: status={} message={}", e.status(), e.getMessage(), e);
        return Result.fail(ErrorCode.SERVICE_BUSY);
    }
}