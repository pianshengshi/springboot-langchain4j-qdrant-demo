package com.example.qdrantdemo.controller;

import com.example.qdrantdemo.common.ApiResult;
import com.example.qdrantdemo.common.DemoException;
import com.example.qdrantdemo.config.DemoProperties;
import com.example.qdrantdemo.dto.DemoDtos;
import com.example.qdrantdemo.service.DashScopeModelService;
import com.example.qdrantdemo.service.DocumentDemoService;
import com.example.qdrantdemo.service.QdrantService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Qdrant 向量数据库演示 Controller。
 *
 * <p>该 Controller 统一暴露 {@code /api/demo} 下的演示接口，覆盖：</p>
 * <ul>
 *     <li>健康检查与依赖服务状态</li>
 *     <li>Qdrant collection 管理</li>
 *     <li>文档入库、语义检索、RAG 问答</li>
 *     <li>point 浏览、统计、查询与删除</li>
 * </ul>
 *
 * <p>前端静态页面、Swagger UI 和 README 中的 curl/PowerShell 示例都基于这里的接口。</p>
 */
@Validated
@RestController
@RequestMapping("/api/demo")
@Tag(name = "Qdrant 演示接口", description = "集合管理、文档入库、语义检索、RAG 问答和 point 管理")
public class DemoController {

    /** 应用配置，用于健康检查中展示 Qdrant 地址等信息 */
    private final DemoProperties properties;

    /** DashScope 模型服务，用于判断 API Key 是否已配置 */
    private final DashScopeModelService modelService;

    /** Qdrant REST 服务，负责 collection 和 point 管理 */
    private final QdrantService qdrantService;

    /** 文档入库、检索和 RAG 编排服务 */
    private final DocumentDemoService documentDemoService;

    /**
     * 构造演示 Controller。
     *
     * @param properties           应用配置
     * @param modelService         DashScope 模型服务
     * @param qdrantService        Qdrant 服务
     * @param documentDemoService  文档演示服务
     */
    public DemoController(
            DemoProperties properties,
            DashScopeModelService modelService,
            QdrantService qdrantService,
            DocumentDemoService documentDemoService
    ) {
        this.properties = properties;
        this.modelService = modelService;
        this.qdrantService = qdrantService;
        this.documentDemoService = documentDemoService;
    }

    /**
     * 查看演示服务运行状态。
     *
     * <p>该接口不会强制要求 DashScope 或 Qdrant 必须可用，主要用于页面顶部状态面板展示。</p>
     */
    @GetMapping("/health")
    @Operation(summary = "查看演示服务状态", description = "检查应用配置、DashScope API Key 是否配置以及 Qdrant 是否可访问。")
    public ApiResult<DemoDtos.HealthResponse> health() {
        boolean reachable = true;
        Map<String, Object> qdrantResponse;
        try {
            qdrantResponse = qdrantService.root();
        } catch (Exception ex) {
            reachable = false;
            qdrantResponse = Map.of("error", ex.getMessage());
        }

        return ApiResult.ok(new DemoDtos.HealthResponse(
                "springboot-langchain4j-qdrant-demo",
                properties.qdrant().baseUrl(),
                qdrantService.defaultCollectionName(),
                modelService.isConfigured(),
                reachable,
                qdrantResponse
        ));
    }

    /**
     * 列出 Qdrant 中所有 collection。
     */
    @GetMapping("/collections")
    @Operation(summary = "列出 Qdrant 集合", description = "调用 Qdrant /collections 接口查看当前实例中的全部集合。")
    public ApiResult<Map<String, Object>> listCollections() {
        return ApiResult.ok(qdrantService.listCollections());
    }

    /**
     * 查看配置文件指定的默认 collection 详情。
     */
    @GetMapping("/collections/current")
    @Operation(summary = "查看当前集合详情", description = "读取配置中的默认集合详情，包含向量配置、point 数量等信息。")
    public ApiResult<DemoDtos.CollectionResponse> currentCollection() {
        return ApiResult.ok(new DemoDtos.CollectionResponse(
                qdrantService.defaultCollectionName(),
                qdrantService.getCollection(qdrantService.defaultCollectionName())
        ));
    }

    /**
     * 创建或重建 Qdrant collection。
     */
    @PutMapping("/collections")
    @Operation(summary = "创建或重建集合", description = "根据向量维度和距离函数创建 Qdrant collection。")
    public ApiResult<DemoDtos.CollectionResponse> createCollection(
            @Valid @RequestBody DemoDtos.CreateCollectionRequest request
    ) {
        String collection = resolveCollection(request.collectionName());
        Map<String, Object> raw = qdrantService.createCollection(
                collection,
                request.vectorSize(),
                request.distance(),
                request.recreate()
        );
        return ApiResult.ok("集合已创建", new DemoDtos.CollectionResponse(collection, raw));
    }

    /**
     * 删除指定 collection。
     */
    @DeleteMapping("/collections/{collectionName}")
    @Operation(summary = "删除集合", description = "删除指定 Qdrant collection，演示集合生命周期管理。")
    public ApiResult<Map<String, Object>> deleteCollection(
            @PathVariable @Parameter(description = "集合名称") String collectionName
    ) {
        return ApiResult.ok("集合已删除", qdrantService.deleteCollection(collectionName));
    }

    /**
     * 为 payload 字段创建索引，提升过滤查询性能。
     */
    @PostMapping("/collections/payload-index")
    @Operation(summary = "创建 payload 索引", description = "为指定 collection 的 category、tags、createdAt 等常用过滤字段创建索引。")
    public ApiResult<Map<String, Object>> createPayloadIndex(
            @Valid @RequestBody DemoDtos.CreatePayloadIndexRequest request
    ) {
        String collection = resolveCollection(request.collectionName());
        return ApiResult.ok(qdrantService.createPayloadIndex(
                collection,
                request.fieldName(),
                request.fieldSchema()
        ));
    }

    /**
     * 将文本内容切分、向量化并写入 Qdrant。
     */
    @PostMapping("/documents")
    @Operation(summary = "文本入库", description = "将文本切分为 chunk，通过 LangChain4j 调用 DashScope embedding 后写入 Qdrant。")
    public ApiResult<DemoDtos.IngestResponse> ingestText(
            @Valid @RequestBody DemoDtos.IngestTextRequest request
    ) {
        return ApiResult.ok("文档已写入向量库", documentDemoService.ingestText(request));
    }

    /**
     * 上传 UTF-8 文本文件并入库。
     *
     * <p>文件内容读取后会走与文本入库相同的切分、向量化和写入流程。</p>
     */
    @PostMapping(value = "/documents/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "文件入库", description = "上传 UTF-8 文本文件，按同样流程切分、向量化并写入 Qdrant。")
    public ApiResult<DemoDtos.IngestResponse> ingestFile(
            @RequestPart("file") @Parameter(description = "UTF-8 文本文件") MultipartFile file,
            @RequestParam @Parameter(description = "文档标题") String title,
            @RequestParam(required = false) @Parameter(description = "文档来源") String source,
            @RequestParam(required = false) @Parameter(description = "业务分类") String category,
            @RequestParam(required = false) @Parameter(description = "英文逗号分隔标签") String tags,
            @RequestParam(required = false) @Parameter(description = "目标集合名称；为空时使用默认集合") String collectionName
    ) {
        if (file.isEmpty()) {
            throw new DemoException("上传文件为空");
        }
        try {
            String text = new String(file.getBytes(), StandardCharsets.UTF_8);
            DemoDtos.IngestTextRequest request = new DemoDtos.IngestTextRequest(
                    collectionName,
                    title,
                    text,
                    StringUtils.hasText(source) ? source : file.getOriginalFilename(),
                    category,
                    parseTags(tags),
                    Map.of("fileName", file.getOriginalFilename(), "contentType", file.getContentType())
            );
            return ApiResult.ok("文件已写入向量库", documentDemoService.ingestText(request));
        } catch (IOException ex) {
            throw new DemoException("读取上传文件失败", ex);
        }
    }

    /**
     * 一键写入内置示例文档，便于首次体验检索和 RAG。
     */
    @PostMapping("/sample-data")
    @Operation(summary = "写入示例数据", description = "快速写入一组介绍 Qdrant 功能的示例文档，便于首次体验检索和 RAG。")
    public ApiResult<List<DemoDtos.IngestResponse>> ingestSampleData(
            @Valid @RequestBody(required = false) DemoDtos.SampleDataRequest request
    ) {
        int count = request == null || request.count() == null ? 6 : request.count();
        String collectionName = request == null ? null : request.collectionName();
        return ApiResult.ok("示例数据已写入", documentDemoService.ingestSampleData(count, collectionName));
    }

    /**
     * 执行语义检索，支持 TopK、分数阈值和 payload 过滤。
     */
    @PostMapping("/search")
    @Operation(summary = "语义检索", description = "把查询文本向量化后，在 Qdrant 中执行 TopK 检索，可叠加分类、标签和 metadata 过滤。")
    public ApiResult<List<DemoDtos.SearchHit>> search(
            @Valid @RequestBody DemoDtos.SearchRequest request
    ) {
        return ApiResult.ok(documentDemoService.search(request));
    }

    /**
     * 执行 RAG 问答：先检索，再调用 DashScope 聊天模型生成答案。
     */
    @PostMapping("/rag/ask")
    @Operation(summary = "RAG 问答", description = "先检索 Qdrant，再把召回片段作为上下文交给 DashScope ChatModel 生成答案。")
    public ApiResult<DemoDtos.RagAskResponse> ask(
            @Valid @RequestBody DemoDtos.RagAskRequest request
    ) {
        return ApiResult.ok(documentDemoService.ask(request));
    }

    /**
     * 使用 Qdrant scroll API 分页浏览 points。
     */
    @PostMapping("/points/scroll")
    @Operation(summary = "分页浏览 points", description = "使用 Qdrant scroll API 查看 payload，可选择是否返回向量。")
    public ApiResult<Map<String, Object>> scroll(
            @Valid @RequestBody DemoDtos.ScrollRequest request
    ) {
        Map<String, Object> filter = qdrantService.buildPayloadFilter(request.category(), request.tags(), null);
        return ApiResult.ok(qdrantService.scroll(
                qdrantService.defaultCollectionName(),
                request.limit() == null ? 20 : request.limit(),
                request.offset(),
                Boolean.TRUE.equals(request.withVector()),
                filter
        ));
    }

    /**
     * 按 point ID 查询单个 point 详情。
     */
    @GetMapping("/points/{pointId}")
    @Operation(summary = "按 ID 查询 point", description = "查询单个 point 的 payload，便于理解 Qdrant point 数据结构。")
    public ApiResult<Map<String, Object>> getPoint(
            @PathVariable @Parameter(description = "Qdrant point ID") String pointId
    ) {
        return ApiResult.ok(qdrantService.getPoint(qdrantService.defaultCollectionName(), pointId));
    }

    /**
     * 统计满足条件的 point 数量。
     */
    @PostMapping("/points/count")
    @Operation(summary = "统计 points 数量", description = "调用 Qdrant count API，可按 payload 条件统计。")
    public ApiResult<Map<String, Object>> count(
            @Valid @RequestBody(required = false) DemoDtos.CountRequest request
    ) {
        DemoDtos.CountRequest safeRequest = request == null
                ? new DemoDtos.CountRequest(null, null, null, true)
                : request;
        Map<String, Object> filter = qdrantService.buildPayloadFilter(
                safeRequest.category(),
                safeRequest.tags(),
                safeRequest.metadataFilters()
        );
        return ApiResult.ok(qdrantService.count(
                qdrantService.defaultCollectionName(),
                filter,
                safeRequest.exact() == null || safeRequest.exact()
        ));
    }

    /**
     * 按 point ID 列表删除向量数据。
     */
    @PostMapping("/points/delete")
    @Operation(summary = "按 ID 删除 points", description = "演示 Qdrant 按 point id 删除向量数据。")
    public ApiResult<Map<String, Object>> deletePoints(
            @Valid @RequestBody DemoDtos.DeletePointsRequest request
    ) {
        return ApiResult.ok("points 已删除", qdrantService.deletePoints(
                qdrantService.defaultCollectionName(),
                request.pointIds()
        ));
    }

    /**
     * 按 payload 过滤条件批量删除 points。
     */
    @PostMapping("/points/delete-by-filter")
    @Operation(summary = "按过滤条件删除 points", description = "演示 Qdrant 根据 payload filter 批量删除。")
    public ApiResult<Map<String, Object>> deleteByFilter(
            @Valid @RequestBody DemoDtos.DeleteByFilterRequest request
    ) {
        Map<String, Object> filter = qdrantService.buildPayloadFilter(
                request.category(),
                request.tags(),
                request.metadataFilters()
        );
        return ApiResult.ok("匹配条件的 points 已删除", qdrantService.deleteByFilter(
                qdrantService.defaultCollectionName(),
                filter
        ));
    }

    /**
     * 解析 collection 名称；若请求未传值则使用默认集合。
     */
    private String resolveCollection(String collectionName) {
        return StringUtils.hasText(collectionName) ? collectionName : qdrantService.defaultCollectionName();
    }

    /**
     * 将英文逗号分隔的标签字符串解析为列表。
     */
    private List<String> parseTags(String tags) {
        if (!StringUtils.hasText(tags)) {
            return List.of();
        }
        return Arrays.stream(tags.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
    }
}
