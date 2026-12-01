package com.agromall.common.exception;

import com.agromall.common.api.ApiResponse;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusinessException(BusinessException exception) {
        return ResponseEntity.status(statusFor(exception.errorCode()))
                .body(ApiResponse.error(exception.errorCode()));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class, ConstraintViolationException.class,
            HttpMessageNotReadableException.class})
    public ResponseEntity<ApiResponse<Void>> handleValidationException(Exception exception) {
        return ResponseEntity.badRequest().body(ApiResponse.error(ErrorCode.VALIDATION_ERROR));
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ApiResponse<Void>> handleNotFound(Exception exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(ErrorCode.ENDPOINT_NOT_FOUND));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotAllowed(HttpRequestMethodNotSupportedException exception) {
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(ApiResponse.error(ErrorCode.METHOD_NOT_ALLOWED));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpectedException(Exception exception) {
        log.error("Unhandled exception", exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error(ErrorCode.INTERNAL_ERROR));
    }

    private HttpStatus statusFor(ErrorCode errorCode) {
        return switch (errorCode) {
            case USER_ALREADY_EXISTS, PRODUCT_UNAVAILABLE, INSUFFICIENT_STOCK, INVALID_ORDER_STATUS,
                 SECKILL_NOT_STARTED, SECKILL_ENDED, SECKILL_SOLD_OUT, SECKILL_ALREADY_BOUGHT,
                 SECKILL_NOT_PUBLISHABLE, SECKILL_ORDER_FAILED, PRODUCT_REVIEW_INVALID, FARMER_APPLICATION_INVALID,
                 PAYMENT_INVALID_STATUS, PAYMENT_EXPIRED -> HttpStatus.CONFLICT;
            case INVALID_CREDENTIALS, UNAUTHORIZED -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN, FARMER_APPLICATION_PENDING, FARMER_APPLICATION_REJECTED -> HttpStatus.FORBIDDEN;
            case VALIDATION_ERROR, CURRENT_PASSWORD_INVALID, PASSWORD_RESET_INVALID,
                 REVIEW_INVALID, AFTER_SALE_INVALID, ADMIN_OPERATION_INVALID,
                 PAYMENT_SIGNATURE_INVALID, PAYMENT_AMOUNT_MISMATCH -> HttpStatus.BAD_REQUEST;
            case PRODUCT_NOT_FOUND, CATEGORY_NOT_FOUND, CART_ITEM_NOT_FOUND, ORDER_NOT_FOUND,
                 SECKILL_ACTIVITY_NOT_FOUND, ADDRESS_NOT_FOUND, FAVORITE_NOT_FOUND, USER_NOT_FOUND,
                 FARMER_PROFILE_NOT_FOUND, AFTER_SALE_NOT_FOUND, PAYMENT_NOT_FOUND,
                 ENDPOINT_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case METHOD_NOT_ALLOWED -> HttpStatus.METHOD_NOT_ALLOWED;
            case PLATFORM_FUNDS_INSUFFICIENT, PLATFORM_FUND_OPERATION_INVALID -> HttpStatus.CONFLICT;
            case INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
            default -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }
}
