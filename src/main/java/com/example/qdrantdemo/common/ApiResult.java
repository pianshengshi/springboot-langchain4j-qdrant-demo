package com.example.qdrantdemo.common;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;

/**
 * 演示项目统一 API 响应包装类。
 *
 * <p>所有 Controller 都返回该结构，前端页面和 Swagger 文档可以按统一格式解析：
 * 先看 {@code success} 判断请求是否成功，再读取 {@code message} 和 {@code data}。</p>
 *
 * @param <T> 业务数据类型，例如集合详情、检索结果列表、RAG 回答等
 */
@Schema(description = "统一接口响应结构")
public record ApiResult<T>(
        /** 请求是否成功执行 */
        @Schema(description = "请求是否成功") boolean success,
        /** 面向调用方的提示信息，成功时通常为 ok 或业务提示，失败时为错误原因 */
        @Schema(description = "响应消息") String message,
        /** 实际业务数据；失败时通常为 null */
        @Schema(description = "响应数据") T data,
        /** 服务端生成响应的时间戳，便于排查日志和前端展示 */
        @Schema(description = "响应时间") OffsetDateTime timestamp
) {

    /**
     * 构造成功响应，使用默认成功消息 {@code ok}。
     *
     * @param data 业务数据
     * @param <T>  数据类型
     * @return 成功响应对象
     */
    public static <T> ApiResult<T> ok(T data) {
        return new ApiResult<>(true, "ok", data, OffsetDateTime.now());
    }

    /**
     * 构造成功响应，并自定义提示消息。
     *
     * @param message 成功提示，例如“文档已写入向量库”
     * @param data    业务数据
     * @param <T>     数据类型
     * @return 成功响应对象
     */
    public static <T> ApiResult<T> ok(String message, T data) {
        return new ApiResult<>(true, message, data, OffsetDateTime.now());
    }

    /**
     * 构造失败响应。
     *
     * @param message 失败原因说明
     * @return 失败响应对象，不包含业务数据
     */
    public static ApiResult<Void> error(String message) {
        return new ApiResult<>(false, message, null, OffsetDateTime.now());
    }
}
