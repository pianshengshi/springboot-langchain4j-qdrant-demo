package com.example.qdrantdemo.service;

import com.example.qdrantdemo.common.DemoException;
import com.example.qdrantdemo.config.DemoProperties;
import dev.langchain4j.community.model.dashscope.QwenChatModel;
import dev.langchain4j.community.model.dashscope.QwenEmbeddingModel;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.data.segment.TextSegment;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

/**
 * DashScope 模型访问服务。
 *
 * <p>该服务是对 LangChain4j DashScope 集成的轻量封装，负责：</p>
 * <ul>
 *     <li>生成单条文本 embedding</li>
 *     <li>批量生成文本片段 embedding</li>
 *     <li>调用聊天模型完成 RAG 回答</li>
 * </ul>
 *
 * <p>模型实例采用懒加载 + 双重检查锁创建，这样即使未配置 API Key，
 * 应用也能正常启动，便于先体验 Qdrant 管理功能。</p>
 */
@Service
public class DashScopeModelService {

    /** 应用配置，包含 DashScope 模型名称、维度和 API Key */
    private final DemoProperties properties;

    /** 懒加载的 embedding 模型实例 */
    private volatile EmbeddingModel embeddingModel;

    /** 懒加载的 chat 模型实例 */
    private volatile ChatModel chatModel;

    /**
     * 构造 DashScope 模型服务。
     *
     * @param properties 应用配置对象
     */
    public DashScopeModelService(DemoProperties properties) {
        this.properties = properties;
    }

    /**
     * 判断 DashScope API Key 是否已配置。
     *
     * @return {@code true} 表示已配置，可调用 embedding/chat；否则只能访问非模型接口
     */
    public boolean isConfigured() {
        return StringUtils.hasText(properties.ai().dashscopeApiKey());
    }

    /**
     * 将单条文本转换为 embedding 向量。
     *
     * @param text 待向量化的文本，例如检索 query 或单个 chunk
     * @return 浮点向量列表，可直接写入 Qdrant 或用于 search
     */
    public List<Float> embedText(String text) {
        ensureApiKey();
        return toList(embeddingModel().embed(text).content().vector());
    }

    /**
     * 批量将文本片段转换为 embedding 向量。
     *
     * @param texts 文本片段列表，通常来自文档切分结果
     * @return 与输入顺序一致的向量列表
     */
    public List<List<Float>> embedSegments(List<String> texts) {
        ensureApiKey();
        if (CollectionUtils.isEmpty(texts)) {
            return List.of();
        }

        List<TextSegment> segments = texts.stream()
                .map(TextSegment::from)
                .toList();
        List<Embedding> embeddings = embeddingModel().embedAll(segments).content();
        return embeddings.stream()
                .map(embedding -> toList(embedding.vector()))
                .toList();
    }

    /**
     * 调用 DashScope 聊天模型生成回答。
     *
     * @param prompt 已拼接好上下文的完整提示词
     * @return 模型生成的文本回答
     */
    public String chat(String prompt) {
        ensureApiKey();
        return chatModel().chat(prompt);
    }

    /**
     * 获取或创建 embedding 模型实例。
     *
     * @return LangChain4j embedding 模型
     */
    private EmbeddingModel embeddingModel() {
        EmbeddingModel local = embeddingModel;
        if (local == null) {
            synchronized (this) {
                local = embeddingModel;
                if (local == null) {
                    local = QwenEmbeddingModel.builder()
                            .apiKey(properties.ai().dashscopeApiKey())
                            .modelName(properties.ai().embeddingModel())
                            .dimension(properties.ai().embeddingDimension())
                            .build();
                    embeddingModel = local;
                }
            }
        }
        return local;
    }

    /**
     * 获取或创建 chat 模型实例。
     *
     * @return LangChain4j chat 模型
     */
    private ChatModel chatModel() {
        ChatModel local = chatModel;
        if (local == null) {
            synchronized (this) {
                local = chatModel;
                if (local == null) {
                    local = QwenChatModel.builder()
                            .apiKey(properties.ai().dashscopeApiKey())
                            .modelName(properties.ai().chatModel())
                            .temperature((float) properties.ai().temperature())
                            .maxTokens(properties.ai().maxTokens())
                            .build();
                    chatModel = local;
                }
            }
        }
        return local;
    }

    /**
     * 校验 API Key 是否已配置。
     *
     * @throws DemoException 未配置时抛出，提示用户设置环境变量
     */
    private void ensureApiKey() {
        if (!isConfigured()) {
            throw new DemoException("未配置 DASHSCOPE_API_KEY，无法调用 DashScope embedding/chat 模型");
        }
    }

    /**
     * 将 {@code float[]} 转为 {@code List<Float>}，便于序列化为 Qdrant REST 请求体。
     *
     * @param vector LangChain4j 返回的原始向量数组
     * @return 包装后的浮点列表
     */
    private List<Float> toList(float[] vector) {
        if (vector == null || vector.length == 0) {
            return List.of();
        }
        Float[] values = new Float[vector.length];
        for (int i = 0; i < vector.length; i++) {
            values[i] = vector[i];
        }
        return List.of(values);
    }
}
