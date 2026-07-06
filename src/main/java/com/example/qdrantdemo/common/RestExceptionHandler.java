package com.example.qdrantdemo.common;

import jakarta.validation.ConstraintViolationException;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.RestClientException;

/**
 * 全局 REST 异常处理器。
 *
 * <p>负责把 Controller 层抛出的各种异常统一转换为 {@link ApiResult} 结构，
 * 让前端页面和 Swagger 调用方都能收到一致的错误格式。</p>
 *
 * <p>仅作用于 {@code controller} 包，避免浏览器请求 favicon 等静态资源时
 * 被误包装成 API 错误响应。</p>
 */
@RestControllerAdvice(basePackages = "com.example.qdrantdemo.controller")
public class RestExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(RestExceptionHandler.class);

    /**
     * 处理演示项目自定义业务异常。
     *
     * @param ex 业务异常
     * @return HTTP 400 和错误消息
     */
    @ExceptionHandler(DemoException.class)
    public ResponseEntity<ApiResult<Void>> handleDemoException(DemoException ex) {
        if (ex.getCause() != null) {
            log.warn("业务异常: {}", ex.getMessage(), ex);
        } else {
            log.warn("业务异常: {}", ex.getMessage());
        }
        return ResponseEntity.badRequest().body(ApiResult.error(ex.getMessage()));
    }

    /**
     * 处理 {@code @Valid} 请求体参数校验失败的情况。
     *
     * @param ex Spring Validation 异常
     * @return 聚合后的字段错误信息
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResult<Void>> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("参数校验失败: {}", message);
        return ResponseEntity.badRequest().body(ApiResult.error(message));
    }

    /**
     * 处理方法参数级别的约束校验异常。
     *
     * @param ex 约束校验异常
     * @return HTTP 400 和错误消息
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiResult<Void>> handleConstraint(ConstraintViolationException ex) {
        log.warn("约束校验失败: {}", ex.getMessage());
        return ResponseEntity.badRequest().body(ApiResult.error(ex.getMessage()));
    }

    /**
     * 处理调用 Qdrant 或其他外部 HTTP 服务失败的情况。
     *
     * @param ex RestClient 调用异常
     * @return HTTP 502 和外部服务错误说明
     */
    @ExceptionHandler(RestClientException.class)
    public ResponseEntity<ApiResult<Void>> handleRestClient(RestClientException ex) {
        log.error("调用外部服务失败", ex);
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(ApiResult.error("调用外部服务失败：" + ex.getMessage()));
    }

    /**
     * 兜底处理未显式捕获的异常。
     *
     * @param ex 未知异常
     * @return HTTP 500 和通用错误说明
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResult<Void>> handleUnexpected(Exception ex) {
        log.error("未处理的异常", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResult.error("服务内部错误：" + ex.getMessage()));
    }
}
