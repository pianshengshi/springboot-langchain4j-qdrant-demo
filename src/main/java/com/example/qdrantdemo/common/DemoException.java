package com.example.qdrantdemo.common;

/**
 * 演示项目中的业务异常。
 *
 * <p>用于表达“可预期的失败场景”，例如：</p>
 * <ul>
 *     <li>未配置 DashScope API Key</li>
 *     <li>上传文件为空</li>
 *     <li>Qdrant 过滤条件为空导致无法删除</li>
 *     <li>文档内容为空无法向量化</li>
 * </ul>
 *
 * <p>该异常会被 {@link RestExceptionHandler} 捕获并转换为友好的 JSON 错误响应，
 * 避免直接把底层异常堆栈暴露给前端页面。</p>
 */
public class DemoException extends RuntimeException {

    /**
     * 使用错误消息构造业务异常。
     *
     * @param message 面向调用方展示的错误说明
     */
    public DemoException(String message) {
        super(message);
    }

    /**
     * 使用错误消息和原始异常构造业务异常。
     *
     * @param message 面向调用方展示的错误说明
     * @param cause   原始异常，例如文件读取失败
     */
    public DemoException(String message, Throwable cause) {
        super(message, cause);
    }
}
