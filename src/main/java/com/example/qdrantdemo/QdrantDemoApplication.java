package com.example.qdrantdemo;

import com.example.qdrantdemo.config.DemoProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Qdrant 向量数据库演示项目的 Spring Boot 启动类。
 *
 * <p>本项目采用单体 Demo 形态：后端 API、Swagger 文档和静态前端页面都由同一个
 * Spring Boot 进程提供，便于本地快速启动、调试和演示 Qdrant 的核心功能。</p>
 *
 * <p>{@link EnableConfigurationProperties} 用于启用 {@link DemoProperties} 配置绑定，
 * 将 {@code application.yml} 中的 Qdrant、DashScope 和文档切分参数统一注入到业务服务中。</p>
 */
@SpringBootApplication
@EnableConfigurationProperties(DemoProperties.class)
public class QdrantDemoApplication {

    /**
     * 应用主入口。
     *
     * @param args 命令行启动参数，通常由 Spring Boot 在启动时解析
     */
    public static void main(String[] args) {
        SpringApplication.run(QdrantDemoApplication.class, args);
    }
}
