package com.example.qdrantdemo.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI / Swagger 文档配置类。
 *
 * <p>用于在 {@code /swagger-ui.html} 页面展示接口分组、接口说明和请求/响应模型，
 * 方便开发者脱离前端页面直接调试 Qdrant 演示 API。</p>
 */
@Configuration
public class OpenApiConfig {

    /**
     * 注册 OpenAPI 文档元信息。
     *
     * @return Swagger 页面展示的项目标题、描述和版本信息
     */
    @Bean
    public OpenAPI qdrantDemoOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Qdrant Vector Database Demo API")
                        .description("Spring Boot + LangChain4j + DashScope + Qdrant 功能演示接口")
                        .version("1.0.0")
                        .contact(new Contact().name("Qdrant Demo"))
                        .license(new License().name("Apache-2.0")));
    }
}
