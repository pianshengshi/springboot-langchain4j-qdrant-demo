package com.example.qdrantdemo.service;

import com.example.qdrantdemo.common.DemoException;
import com.example.qdrantdemo.config.DemoProperties;
import com.example.qdrantdemo.dto.DemoDtos;
import dev.langchain4j.data.document.Document;
import dev.langchain4j.data.document.DocumentSplitter;
import dev.langchain4j.data.document.splitter.DocumentSplitters;
import dev.langchain4j.data.segment.TextSegment;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

/**
 * 文档入库、语义检索与 RAG 编排服务。
 *
 * <p>该服务位于“模型层”和“向量库层”之间，负责把业务请求串成完整流程：</p>
 * <ol>
 *     <li>接收文本或文件内容</li>
 *     <li>使用 LangChain4j 做文档切分</li>
 *     <li>调用 DashScope 生成 embedding</li>
 *     <li>组装 payload 并写入 Qdrant</li>
 *     <li>在检索和 RAG 场景下读取 Qdrant 结果并交给聊天模型</li>
 * </ol>
 */
@Service
public class DocumentDemoService {

    /** 应用配置，主要读取文档切分参数 */
    private final DemoProperties properties;

    /** DashScope 模型访问服务 */
    private final DashScopeModelService modelService;

    /** Qdrant REST 访问服务 */
    private final QdrantService qdrantService;

    /**
     * 构造文档演示服务。
     *
     * @param properties     应用配置
     * @param modelService   DashScope 模型服务
     * @param qdrantService  Qdrant 访问服务
     */
    public DocumentDemoService(
            DemoProperties properties,
            DashScopeModelService modelService,
            QdrantService qdrantService
    ) {
        this.properties = properties;
        this.modelService = modelService;
        this.qdrantService = qdrantService;
    }

    /**
     * 将文本内容切分、向量化并写入 Qdrant。
     *
     * <p>一份逻辑文档会被切分为多个 chunk，每个 chunk 对应一个 Qdrant point。
     * 所有 chunk 共享同一个 {@code documentId}，便于后续按文档维度理解数据。</p>
     *
     * @param request 文本入库请求
     * @return 入库结果，包含文档 ID、chunk 数量和 point ID 列表
     */
    public DemoDtos.IngestResponse ingestText(DemoDtos.IngestTextRequest request) {
        String documentId = UUID.randomUUID().toString();
        OffsetDateTime createdAt = OffsetDateTime.now();
        List<String> chunks = splitText(request.text());
        if (chunks.isEmpty()) {
            throw new DemoException("文档内容为空，无法向量化");
        }

        List<List<Float>> vectors = modelService.embedSegments(chunks);
        List<Map<String, Object>> points = new ArrayList<>();
        List<String> pointIds = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i++) {
            String pointId = UUID.randomUUID().toString();
            pointIds.add(pointId);

            Map<String, Object> payload = basePayload(
                    documentId,
                    pointId,
                    request.title(),
                    chunks.get(i),
                    i,
                    request.source(),
                    request.category(),
                    request.tags(),
                    request.metadata(),
                    createdAt
            );

            Map<String, Object> point = new LinkedHashMap<>();
            point.put("id", pointId);
            point.put("vector", vectors.get(i));
            point.put("payload", payload);
            points.add(point);
        }

        qdrantService.upsertPoints(resolveCollection(request.collectionName()), points);
        return new DemoDtos.IngestResponse(documentId, request.title(), chunks.size(), pointIds, createdAt);
    }

    /**
     * 执行语义检索。
     *
     * <p>流程：query 向量化 -> 构造 payload filter -> 调用 Qdrant search -> 解析命中结果。</p>
     *
     * @param request 检索请求
     * @return 结构化的检索命中列表
     */
    public List<DemoDtos.SearchHit> search(DemoDtos.SearchRequest request) {
        int topK = request.topK() == null ? 5 : request.topK();
        List<Float> queryVector = modelService.embedText(request.query());
        Map<String, Object> filter = qdrantService.buildPayloadFilter(
                request.category(),
                request.tags(),
                request.metadataFilters()
        );
        Map<String, Object> raw = qdrantService.search(
                resolveCollection(request.collectionName()),
                queryVector,
                topK,
                request.minScore(),
                filter
        );
        return parseSearchHits(raw);
    }

    /**
     * 执行 RAG 问答。
     *
     * <p>先基于用户问题做向量检索，再把召回片段拼接为上下文，
     * 最后调用 DashScope ChatModel 生成最终答案。</p>
     *
     * @param request RAG 问答请求
     * @return 模型回答、引用片段和上下文预览
     */
    public DemoDtos.RagAskResponse ask(DemoDtos.RagAskRequest request) {
        DemoDtos.SearchRequest searchRequest = new DemoDtos.SearchRequest(
                null,
                request.question(),
                request.topK() == null ? 5 : request.topK(),
                null,
                request.category(),
                request.tags(),
                null
        );
        List<DemoDtos.SearchHit> references = search(searchRequest);
        String context = buildContext(references);
        String prompt = buildRagPrompt(request.question(), request.systemPrompt(), context);
        String answer = modelService.chat(prompt);
        return new DemoDtos.RagAskResponse(answer, references, context);
    }

    /**
     * 批量写入内置示例文档，便于首次体验检索和 RAG。
     *
     * @param count          需要写入的示例文档份数
     * @param collectionName 目标集合名称；为空时使用默认集合
     * @return 每份示例文档的入库结果
     */
    public List<DemoDtos.IngestResponse> ingestSampleData(int count, String collectionName) {
        List<DemoDtos.IngestTextRequest> samples = sampleDocuments();
        int size = Math.min(count, samples.size());
        List<DemoDtos.IngestResponse> responses = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            DemoDtos.IngestTextRequest sample = samples.get(i);
            DemoDtos.IngestTextRequest request = new DemoDtos.IngestTextRequest(
                    collectionName,
                    sample.title(),
                    sample.text(),
                    sample.source(),
                    sample.category(),
                    sample.tags(),
                    sample.metadata()
            );
            responses.add(ingestText(request));
        }
        return responses;
    }

    /**
     * 解析目标 collection 名称。
     */
    private String resolveCollection(String collectionName) {
        return StringUtils.hasText(collectionName) ? collectionName : qdrantService.defaultCollectionName();
    }

    /**
     * 构造写入 Qdrant 的 payload 结构。
     *
     * <p>payload 中同时保存展示字段（title、text）和过滤字段（category、tags、metadata），
     * 这样前端页面可以直接展示，也便于演示 payload filter。</p>
     */
    private Map<String, Object> basePayload(
            String documentId,
            String pointId,
            String title,
            String text,
            int chunkIndex,
            String source,
            String category,
            List<String> tags,
            Map<String, Object> metadata,
            OffsetDateTime createdAt
    ) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("documentId", documentId);
        payload.put("pointId", pointId);
        payload.put("title", title);
        payload.put("text", text);
        payload.put("chunkIndex", chunkIndex);
        payload.put("source", StringUtils.hasText(source) ? source : "manual");
        payload.put("category", StringUtils.hasText(category) ? category : "default");
        payload.put("tags", normalizeTags(tags));
        payload.put("metadata", metadata == null ? Map.of() : metadata);
        payload.put("createdAt", createdAt.toString());
        return payload;
    }

    /**
     * 使用 LangChain4j 递归切分器将长文本拆分为多个 chunk。
     *
     * @param text 原始文本
     * @return 非空 chunk 列表
     */
    private List<String> splitText(String text) {
        String normalized = text == null ? "" : text.replace("\r\n", "\n").trim();
        if (!StringUtils.hasText(normalized)) {
            return List.of();
        }

        int chunkSize = Math.max(100, properties.ai().chunkSize());
        int overlap = Math.min(properties.ai().chunkOverlap(), chunkSize / 2);
        DocumentSplitter splitter = DocumentSplitters.recursive(chunkSize, overlap);
        return splitter.split(Document.from(normalized)).stream()
                .map(TextSegment::text)
                .map(String::trim)
                .filter(StringUtils::hasText)
                .toList();
    }

    /**
     * 将 Qdrant search 原始响应解析为前端友好的命中结果列表。
     *
     * @param raw Qdrant 原始 JSON 响应
     * @return 结构化检索结果
     */
    @SuppressWarnings("unchecked")
    private List<DemoDtos.SearchHit> parseSearchHits(Map<String, Object> raw) {
        Object result = raw == null ? null : raw.get("result");
        if (!(result instanceof List<?> items)) {
            return List.of();
        }

        List<DemoDtos.SearchHit> hits = new ArrayList<>();
        for (Object item : items) {
            if (!(item instanceof Map<?, ?> rawHit)) {
                continue;
            }
            Map<String, Object> hit = (Map<String, Object>) rawHit;
            Map<String, Object> payload = hit.get("payload") instanceof Map<?, ?> rawPayload
                    ? (Map<String, Object>) rawPayload
                    : Map.of();

            hits.add(new DemoDtos.SearchHit(
                    String.valueOf(hit.get("id")),
                    number(hit.get("score")),
                    string(payload.get("text")),
                    string(payload.get("title")),
                    string(payload.get("documentId")),
                    string(payload.get("category")),
                    stringList(payload.get("tags")),
                    payload
            ));
        }
        return hits;
    }

    /**
     * 将检索命中结果拼接为 RAG 上下文文本。
     *
     * @param hits 检索结果
     * @return 可直接放入 prompt 的上下文字符串
     */
    private String buildContext(List<DemoDtos.SearchHit> hits) {
        if (CollectionUtils.isEmpty(hits)) {
            return "没有检索到相关上下文。";
        }

        StringBuilder context = new StringBuilder();
        for (int i = 0; i < hits.size(); i++) {
            DemoDtos.SearchHit hit = hits.get(i);
            context.append("[").append(i + 1).append("] ")
                    .append("title=").append(hit.title()).append(", ")
                    .append("score=").append(String.format("%.4f", hit.score())).append("\n")
                    .append(hit.text()).append("\n\n");
        }
        return context.toString().trim();
    }

    /**
     * 构造 RAG 提示词，把系统提示、检索上下文和用户问题组合在一起。
     *
     * @param question     用户问题
     * @param systemPrompt 自定义系统提示词
     * @param context      检索得到的上下文
     * @return 完整 prompt
     */
    private String buildRagPrompt(String question, String systemPrompt, String context) {
        String prompt = StringUtils.hasText(systemPrompt)
                ? systemPrompt
                : "你是一个严谨的中文知识库问答助手。请只基于给定上下文回答；如果上下文不足，请明确说明无法从知识库确认。";
        return """
                %s

                知识库上下文：
                %s

                用户问题：
                %s

                回答要求：
                1. 用中文回答。
                2. 尽量引用上下文中的事实，不要编造。
                3. 如有必要，在回答末尾列出参考片段编号。
                """.formatted(prompt, context, question);
    }

    /**
     * 内置示例文档集合，用于演示 Qdrant 常见概念。
     *
     * @return 示例文档请求列表
     */
    private List<DemoDtos.IngestTextRequest> sampleDocuments() {
        return List.of(
                new DemoDtos.IngestTextRequest(
                        null,
                        "Qdrant 集合与向量维度",
                        "Qdrant 的 Collection 类似关系型数据库中的表，用于保存同一种向量维度和距离函数的数据。创建集合时需要声明向量 size 和 distance，例如 text-embedding-v3 常见演示维度为 1024，距离函数可以选择 Cosine。",
                        "sample",
                        "qdrant",
                        List.of("collection", "vector"),
                        Map.of("level", "basic")
                ),
                new DemoDtos.IngestTextRequest(
                        null,
                        "Point 与 Payload",
                        "Qdrant 中的 Point 包含 id、vector 和 payload。vector 用于相似度检索，payload 用于保存标题、分类、标签、来源等业务字段，并可以参与过滤查询。",
                        "sample",
                        "qdrant",
                        List.of("point", "payload"),
                        Map.of("level", "basic")
                ),
                new DemoDtos.IngestTextRequest(
                        null,
                        "语义检索流程",
                        "语义检索通常先把用户查询转换为 embedding，然后在 Qdrant 中按向量相似度搜索 TopK 结果。结合 score_threshold 可以过滤相关性较低的结果。",
                        "sample",
                        "search",
                        List.of("search", "embedding"),
                        Map.of("level", "intermediate")
                ),
                new DemoDtos.IngestTextRequest(
                        null,
                        "Payload 过滤",
                        "Qdrant 支持通过 payload filter 限定检索范围，例如按 category 精确匹配、按 tags 匹配数组字段、按 metadata 中的自定义字段过滤。",
                        "sample",
                        "filter",
                        List.of("payload", "filter"),
                        Map.of("level", "intermediate")
                ),
                new DemoDtos.IngestTextRequest(
                        null,
                        "RAG 问答",
                        "RAG 会先从向量数据库召回相关文本片段，再把这些片段作为上下文交给大语言模型生成答案。这样可以把私有知识库内容注入模型回答过程。",
                        "sample",
                        "rag",
                        List.of("rag", "chat"),
                        Map.of("level", "advanced")
                ),
                new DemoDtos.IngestTextRequest(
                        null,
                        "Payload 索引",
                        "当某些 payload 字段经常用于过滤时，可以为这些字段创建索引，例如 category keyword 索引或 createdAt datetime 索引。索引有助于提升过滤查询性能。",
                        "sample",
                        "index",
                        List.of("payload", "index"),
                        Map.of("level", "advanced")
                )
        );
    }

    /**
     * 规范化标签列表：去空、去重、去首尾空格。
     */
    private List<String> normalizeTags(List<String> tags) {
        if (CollectionUtils.isEmpty(tags)) {
            return List.of();
        }
        return tags.stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .distinct()
                .toList();
    }

    /**
     * 将 payload 中的 tags 字段安全转换为字符串列表。
     */
    @SuppressWarnings("unchecked")
    private List<String> stringList(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        if (value instanceof String text && StringUtils.hasText(text)) {
            return List.of(text);
        }
        return List.of();
    }

    /**
     * 将对象安全转换为字符串，null 时返回空串。
     */
    private String string(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    /**
     * 将对象安全转换为 double，无法转换时返回 0。
     */
    private double number(Object value) {
        return value instanceof Number number ? number.doubleValue() : 0D;
    }
}
