package com.example.qdrantdemo;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Spring Boot 应用上下文加载测试。
 *
 * <p>该测试只验证 Spring 容器能否正常启动，不依赖 Qdrant 和 DashScope 的真实连通性。</p>
 */
@SpringBootTest
class QdrantDemoApplicationTests {

    /**
     * 验证应用上下文可以成功加载。
     */
    @Test
    void contextLoads() {
    }
}
