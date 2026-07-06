package com.example.qdrantdemo.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * 演示 API 使用的请求与响应 DTO 集合。
 *
 * <p>本类采用“工具类 + 多个内部 record”的组织方式，目的是：</p>
 * <ul>
 *     <li>让 Controller、Service 和 Swagger 共享同一套类型定义</li>
 *     <li>避免为每个接口单独创建大量小文件</li>
 *     <li>通过 {@link Schema} 注解同时服务接口文档和前端联调</li>
 * </ul>
 */
public final class DemoDtos {

    /**
     * 私有构造方法，禁止实例化工具类。
     */
    private DemoDtos() {
    }

    /**
     * 健康检查响应。
     *
     * @param application         当前应用名称
     * @param qdrantBaseUrl       Qdrant REST 地址
     * @param collectionName      默认 collection 名称
     * @param dashScopeConfigured DashScope API Key 是否已配置
     * @param qdrantReachable     Qdrant 服务是否可访问
     * @param qdrantResponse      Qdrant 根路径原始响应，便于排查连接问题
     */
    @Schema(description = "应用和依赖服务状态")
    public record HealthResponse(
            @Schema(description = "应用名称") String application,
            @Schema(description = "Qdrant 服务地址") String qdrantBaseUrl,
            @Schema(description = "当前集合名") String collectionName,
            @Schema(description = "DashScope API Key 是否已配置") boolean dashScopeConfigured,
            @Schema(description = "Qdrant 访问是否正常") boolean qdrantReachable,
            @Schema(description = "Qdrant 原始响应") Map<String, Object> qdrantResponse
    ) {
    }

    /**
     * 创建或重建 Qdrant collection 的请求参数。
     *
     * @param collectionName 目标集合名称；为空时使用配置文件中的默认集合
     * @param vectorSize     向量维度；为空时使用 {@code demo.qdrant.vector-size}
     * @param distance       距离函数，例如 Cosine、Dot、Euclid、Manhattan
     * @param recreate       是否在创建前先删除已存在集合
     */
    @Schema(description = "创建集合请求")
    public record CreateCollectionRequest(
            @Schema(description = "集合名称；为空时使用配置中的默认集合") String collectionName,
            @Schema(description = "向量维度；默认取配置 demo.qdrant.vector-size") Integer vectorSize,
            @Schema(description = "距离函数：Cosine、Dot、Euclid、Manhattan") String distance,
            @Schema(description = "集合存在时是否先删除再创建") boolean recreate
    ) {
    }

    /**
     * collection 相关操作的统一响应结构。
     *
     * @param collectionName 实际操作的集合名称
     * @param raw            Qdrant 原始响应内容
     */
    @Schema(description = "集合操作响应")
    public record CollectionResponse(
            @Schema(description = "集合名称") String collectionName,
            @Schema(description = "Qdrant 返回内容") Map<String, Object> raw
    ) {
    }

    /**
     * 文本入库请求。
     *
     * @param collectionName 目标集合名称；为空时使用配置文件中的默认集合
     * @param title          文档标题，会写入 payload 并在检索结果中展示
     * @param text           待切分和向量化的正文内容
     * @param source         文档来源，例如 manual、sample、upload
     * @param category       业务分类，可用于 payload 过滤
     * @param tags           标签列表，可用于 payload 过滤
     * @param metadata       自定义元数据，会以 {@code metadata.xxx} 形式参与过滤
     */
    @Schema(description = "文档入库请求")
    public record IngestTextRequest(
            @Schema(description = "目标集合名称；为空时使用配置中的默认集合")
            String collectionName,

            @NotBlank
            @Schema(description = "文档标题", example = "Qdrant 简介")
            String title,

            @NotBlank
            @Schema(description = "待向量化的正文文本")
            String text,

            @Schema(description = "文档来源", example = "manual")
            String source,

            @Schema(description = "业务分类", example = "vector-db")
            String category,

            @Schema(description = "标签列表", example = "[\"qdrant\", \"demo\"]")
            List<String> tags,

            @Schema(description = "自定义元数据，会写入 Qdrant payload")
            Map<String, Object> metadata
    ) {
    }

    /**
     * 文本入库结果。
     *
     * @param documentId 逻辑文档 ID，一份文档可能对应多个 point
     * @param title      文档标题
     * @param chunkCount 切分后的文本片段数量
     * @param pointIds   写入 Qdrant 的 point ID 列表
     * @param createdAt  入库时间
     */
    @Schema(description = "文档入库响应")
    public record IngestResponse(
            @Schema(description = "文档 ID") String documentId,
            @Schema(description = "标题") String title,
            @Schema(description = "切分后的 chunk 数量") int chunkCount,
            @Schema(description = "写入 Qdrant 的 point ID") List<String> pointIds,
            @Schema(description = "写入时间") OffsetDateTime createdAt
    ) {
    }

    /**
     * 语义检索请求。
     *
     * @param collectionName   目标集合名称；为空时使用配置文件中的默认集合
     * @param query            查询文本，会先转为 embedding 再检索
     * @param topK             返回结果数量上限
     * @param minScore         相似度阈值，为空表示不过滤低分结果
     * @param category         分类精确匹配过滤
     * @param tags             标签过滤，任意一个标签命中即可
     * @param metadataFilters  metadata 精确匹配过滤
     */
    @Schema(description = "语义检索请求")
    public record SearchRequest(
            @Schema(description = "目标集合名称；为空时使用配置中的默认集合")
            String collectionName,

            @NotBlank
            @Schema(description = "查询文本")
            String query,

            @Min(1) @Max(50)
            @Schema(description = "返回数量", defaultValue = "5")
            Integer topK,

            @Schema(description = "相似度阈值；为空时不限制", example = "0.5")
            Double minScore,

            @Schema(description = "分类过滤")
            String category,

            @Schema(description = "标签过滤，任意一个标签匹配即可")
            List<String> tags,

            @Schema(description = "额外 payload 精确匹配过滤")
            Map<String, Object> metadataFilters
    ) {
    }

    /**
     * 单条语义检索命中结果。
     *
     * @param id         Qdrant point ID
     * @param score      相似度分数
     * @param text       命中的文本片段
     * @param title      所属文档标题
     * @param documentId 所属逻辑文档 ID
     * @param category   业务分类
     * @param tags       标签列表
     * @param payload    完整 payload，便于前端调试
     */
    @Schema(description = "语义检索结果")
    public record SearchHit(
            @Schema(description = "Qdrant point ID") String id,
            @Schema(description = "相似度分数") double score,
            @Schema(description = "文本片段") String text,
            @Schema(description = "文档标题") String title,
            @Schema(description = "文档 ID") String documentId,
            @Schema(description = "分类") String category,
            @Schema(description = "标签") List<String> tags,
            @Schema(description = "完整 payload") Map<String, Object> payload
    ) {
    }

    /**
     * RAG 问答请求。
     *
     * @param question     用户自然语言问题
     * @param topK         检索上下文片段数量
     * @param category     检索时的分类过滤
     * @param tags         检索时的标签过滤
     * @param systemPrompt 自定义系统提示词；为空时使用默认中文助手提示词
     */
    @Schema(description = "RAG 问答请求")
    public record RagAskRequest(
            @NotBlank
            @Schema(description = "用户问题")
            String question,

            @Min(1) @Max(20)
            @Schema(description = "检索上下文数量", defaultValue = "5")
            Integer topK,

            @Schema(description = "分类过滤")
            String category,

            @Schema(description = "标签过滤")
            List<String> tags,

            @Schema(description = "系统提示词；为空时使用默认中文助手提示词")
            String systemPrompt
    ) {
    }

    /**
     * RAG 问答响应。
     *
     * @param answer         大模型最终回答
     * @param references     参与回答的检索片段
     * @param contextPreview 发送给模型的上下文预览，便于调试 RAG 过程
     */
    @Schema(description = "RAG 问答响应")
    public record RagAskResponse(
            @Schema(description = "模型回答") String answer,
            @Schema(description = "引用的检索片段") List<SearchHit> references,
            @Schema(description = "实际发送给模型的上下文预览") String contextPreview
    ) {
    }

    /**
     * Qdrant scroll 分页浏览请求。
     *
     * @param limit      每页返回数量
     * @param offset     分页偏移量；首次查询可为空
     * @param withVector 是否返回向量数据，默认 false
     * @param category   分类过滤
     * @param tags       标签过滤
     */
    @Schema(description = "滚动浏览 point 请求")
    public record ScrollRequest(
            @Min(1) @Max(100)
            @Schema(description = "每页数量", defaultValue = "20")
            Integer limit,

            @Schema(description = "Qdrant scroll offset，首次查询为空")
            Object offset,

            @Schema(description = "是否返回向量；向量很大，默认 false")
            Boolean withVector,

            @Schema(description = "分类过滤")
            String category,

            @Schema(description = "标签过滤")
            List<String> tags
    ) {
    }

    /**
     * 按 point ID 删除请求。
     *
     * @param pointIds 待删除的 point ID 列表，最多 200 个
     */
    @Schema(description = "删除 point 请求")
    public record DeletePointsRequest(
            @NotEmpty
            @Size(max = 200)
            @Schema(description = "待删除的 point ID 列表")
            List<String> pointIds
    ) {
    }

    /**
     * 按 payload 过滤条件删除请求。
     *
     * @param category         分类过滤
     * @param tags             标签过滤
     * @param metadataFilters  metadata 精确匹配过滤
     */
    @Schema(description = "按过滤条件删除请求")
    public record DeleteByFilterRequest(
            @Schema(description = "分类过滤")
            String category,

            @Schema(description = "标签过滤")
            List<String> tags,

            @Schema(description = "额外 payload 精确匹配过滤")
            Map<String, Object> metadataFilters
    ) {
    }

    /**
     * 创建 payload 字段索引的请求。
     *
     * @param collectionName 目标集合名称；为空时使用配置文件中的默认集合
     * @param fieldName      payload 字段名，例如 category、tags
     * @param fieldSchema    字段索引类型，例如 keyword、datetime
     */
    @Schema(description = "创建 payload 索引请求")
    public record CreatePayloadIndexRequest(
            @Schema(description = "目标集合名称；为空时使用配置中的默认集合")
            String collectionName,

            @NotBlank
            @Schema(description = "payload 字段名", example = "category")
            String fieldName,

            @NotBlank
            @Schema(description = "字段类型：keyword、integer、float、bool、datetime、text")
            String fieldSchema
    ) {
    }

    /**
     * 统计 point 数量请求。
     *
     * @param category         分类过滤
     * @param tags             标签过滤
     * @param metadataFilters  metadata 精确匹配过滤
     * @param exact            是否精确计数
     */
    @Schema(description = "数量统计请求")
    public record CountRequest(
            @Schema(description = "分类过滤")
            String category,

            @Schema(description = "标签过滤")
            List<String> tags,

            @Schema(description = "额外 payload 精确匹配过滤")
            Map<String, Object> metadataFilters,

            @Schema(description = "是否精确计数", defaultValue = "true")
            Boolean exact
    ) {
    }

    /**
     * 文件上传入库时附带的元数据表单。
     *
     * @param title    文档标题
     * @param source   文档来源
     * @param category 业务分类
     * @param tags     英文逗号分隔的标签字符串
     */
    @Schema(description = "文件上传元数据")
    public record FileIngestForm(
            @NotBlank
            @Schema(description = "文档标题")
            String title,

            @Schema(description = "文档来源")
            String source,

            @Schema(description = "业务分类")
            String category,

            @Schema(description = "英文逗号分隔标签")
            String tags
    ) {
    }

    /**
     * 一键写入示例数据的请求。
     *
     * @param count          需要写入的示例文档份数，最大 20
     * @param collectionName 目标集合名称；为空时使用配置文件中的默认集合
     */
    @Schema(description = "示例数据请求")
    public record SampleDataRequest(
            @Positive
            @Max(20)
            @Schema(description = "示例文档份数", defaultValue = "6")
            Integer count,

            @Schema(description = "目标集合名称；为空时使用配置中的默认集合")
            String collectionName
    ) {
    }
}
