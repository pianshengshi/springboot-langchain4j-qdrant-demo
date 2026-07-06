package com.example.qdrantdemo.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * 演示项目统一配置对象。
 *
 * <p>对应 {@code application.yml} 中 {@code demo.*} 前缀的配置项，
 * 将 Qdrant 连接参数、DashScope 模型参数和文档切分参数集中管理，
 * 便于在 README 和前端页面中统一说明可调项。</p>
 *
 * @param qdrant Qdrant 向量数据库相关配置
 * @param ai     DashScope 模型与文档切分相关配置
 */
@Validated
@ConfigurationProperties(prefix = "demo")
public record DemoProperties(
        @Valid Qdrant qdrant,
        @Valid Ai ai
) {

    /**
     * Qdrant 连接与 collection 默认配置。
     *
     * @param baseUrl         Qdrant REST 服务地址，例如 {@code http://localhost:6333}
     * @param collectionName  默认 collection 名称，演示接口未显式传集合名时使用
     * @param vectorSize      默认向量维度，需与 embedding 模型输出维度保持一致
     * @param distance        默认距离函数，例如 Cosine、Dot、Euclid
     * @param timeoutSeconds  调用 Qdrant REST API 的超时时间（秒）
     */
    public record Qdrant(
            @NotBlank String baseUrl,
            @NotBlank String collectionName,
            @Positive int vectorSize,
            @NotBlank String distance,
            @Min(1) @Max(120) int timeoutSeconds
    ) {
    }

    /**
     * DashScope 模型调用与文档切分配置。
     *
     * @param dashscopeApiKey     DashScope API Key，通常通过环境变量 {@code DASHSCOPE_API_KEY} 注入
     * @param embeddingModel      embedding 模型名称，例如 {@code text-embedding-v3}
     * @param embeddingDimension  embedding 输出维度，需与 Qdrant collection 向量维度一致
     * @param chatModel           聊天模型名称，例如 {@code qwen-plus}
     * @param temperature         聊天模型温度，控制回答随机性
     * @param maxTokens           聊天模型最大输出 token 数
     * @param chunkSize           文档切分的最大字符数
     * @param chunkOverlap        相邻 chunk 的重叠字符数，用于提升上下文连续性
     */
    public record Ai(
            String dashscopeApiKey,
            @NotBlank String embeddingModel,
            @Positive int embeddingDimension,
            @NotBlank String chatModel,
            @DecimalMin("0.0") @DecimalMax("2.0") double temperature,
            @Min(1) @Max(8192) int maxTokens,
            @Min(100) int chunkSize,
            @Min(0) int chunkOverlap
    ) {
    }
}
