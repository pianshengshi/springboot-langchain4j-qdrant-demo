package com.example.qdrantdemo.config;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 处理浏览器自动发起的 favicon 请求。
 *
 * <p>浏览器打开页面时通常会额外请求 {@code /favicon.ico}。
 * 若项目中没有该静态文件，Spring Boot 3 会抛出静态资源缺失异常。
 * 这里提供一个空响应占位，避免控制台出现报错堆栈。</p>
 */
@Controller
public class FaviconController {

    /**
     * 返回空内容，表示当前 Demo 未配置站点图标。
     */
    @GetMapping("/favicon.ico")
    public ResponseEntity<Void> favicon() {
        return ResponseEntity.noContent().build();
    }
}
