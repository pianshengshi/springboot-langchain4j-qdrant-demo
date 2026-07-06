package com.example.qdrantdemo.service;

import com.example.qdrantdemo.common.DemoException;
import com.example.qdrantdemo.config.DemoProperties;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Qdrant REST API 访问服务。
 *
 * <p>本 Demo 有意通过显式 REST 调用来演示 Qdrant 的数据库层能力，而不是把所有操作都隐藏在
 * LangChain4j EmbeddingStore 背后。这样可以更直观地展示：</p>
 * <ul>
 *     <li>collection 生命周期管理</li>
 *     <li>point 写入、检索、scroll、count、删除</li>
 *     <li>payload filter 与 payload index</li>
 * </ul>
 */
@Service
public class QdrantService {

    /** Qdrant REST 响应反序列化类型，统一按 {@code Map<String, Object>} 处理 */
    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE =
            new ParameterizedTypeReference<>() {
            };

    /** 应用配置，读取 Qdrant 地址、默认集合和超时时间 */
    private final DemoProperties properties;

    /** 访问 Qdrant REST API 的 HTTP 客户端 */
    private final RestClient restClient;

    /**
     * 构造 Qdrant 服务，并初始化带超时配置的 RestClient。
     *
     * @param properties 应用配置
     */
    public QdrantService(DemoProperties properties) {
        this.properties = properties;

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        Duration timeout = Duration.ofSeconds(properties.qdrant().timeoutSeconds());
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);

        this.restClient = RestClient.builder()
                .baseUrl(normalizeBaseUrl(properties.qdrant().baseUrl()))
                .requestFactory(requestFactory)
                .build();
    }

    /**
     * 获取配置文件中的默认 collection 名称。
     *
     * @return 默认集合名
     */
    public String defaultCollectionName() {
        return properties.qdrant().collectionName();
    }

    /**
     * 调用 Qdrant 根路径，用于健康检查和连通性测试。
     *
     * @return Qdrant 根路径响应
     */
    public Map<String, Object> root() {
        return restClient.get().uri("/").retrieve().body(MAP_TYPE);
    }

    /**
     * 列出当前 Qdrant 实例中的所有 collection。
     *
     * @return Qdrant {@code /collections} 接口响应
     */
    public Map<String, Object> listCollections() {
        return restClient.get().uri("/collections").retrieve().body(MAP_TYPE);
    }

    /**
     * 查询指定 collection 的详细信息。
     *
     * @param collectionName 集合名称；为空时使用默认集合
     * @return collection 详情，包括向量配置和 point 数量等
     */
    public Map<String, Object> getCollection(String collectionName) {
        return restClient.get()
                .uri("/collections/{collection}", resolveCollection(collectionName))
                .retrieve()
                .body(MAP_TYPE);
    }

    /**
     * 创建 Qdrant collection。
     *
     * <p>当 {@code recreate=true} 时，会先尝试删除同名 collection，再重新创建，
     * 便于 Demo 环境快速重置数据。</p>
     *
     * @param collectionName 集合名称
     * @param vectorSize     向量维度；为空时使用配置默认值
     * @param distance       距离函数；为空时使用配置默认值
     * @param recreate       是否先删除后创建
     * @return Qdrant 创建 collection 的原始响应
     */
    public Map<String, Object> createCollection(
            String collectionName,
            Integer vectorSize,
            String distance,
            boolean recreate
    ) {
        String collection = resolveCollection(collectionName);
        if (recreate) {
            deleteCollectionIfExists(collection);
        }

        Map<String, Object> vectors = new LinkedHashMap<>();
        vectors.put("size", vectorSize == null ? properties.qdrant().vectorSize() : vectorSize);
        vectors.put("distance", StringUtils.hasText(distance) ? distance : properties.qdrant().distance());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("vectors", vectors);

        return restClient.put()
                .uri("/collections/{collection}", collection)
                .body(body)
                .retrieve()
                .body(MAP_TYPE);
    }

    /**
     * 删除指定 collection。
     *
     * @param collectionName 集合名称
     * @return Qdrant 删除 collection 的原始响应
     */
    public Map<String, Object> deleteCollection(String collectionName) {
        return restClient.delete()
                .uri("/collections/{collection}", resolveCollection(collectionName))
                .retrieve()
                .body(MAP_TYPE);
    }

    /**
     * 如果 collection 存在则删除；不存在时不抛出异常。
     *
     * <p>该方法主要用于“重建集合”这类便捷演示操作。</p>
     *
     * @param collectionName 集合名称
     */
    public void deleteCollectionIfExists(String collectionName) {
        try {
            deleteCollection(collectionName);
        } catch (RestClientException ignored) {
            // 重建集合时，如果原集合不存在，不应中断后续创建流程
        }
    }

    /**
     * 为 payload 字段创建索引。
     *
     * @param collectionName 集合名称
     * @param fieldName      payload 字段名
     * @param fieldSchema    索引类型，例如 keyword、datetime
     * @return Qdrant 创建索引的原始响应
     */
    public Map<String, Object> createPayloadIndex(String collectionName, String fieldName, String fieldSchema) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("field_name", fieldName);
        body.put("field_schema", fieldSchema);

        return restClient.put()
                .uri(uriBuilder -> uriBuilder
                        .path("/collections/{collection}/index")
                        .queryParam("wait", true)
                        .build(resolveCollection(collectionName)))
                .body(body)
                .retrieve()
                .body(MAP_TYPE);
    }

    /**
     * 批量 upsert points 到指定 collection。
     *
     * @param collectionName 集合名称
     * @param points         point 列表，每个 point 包含 id、vector、payload
     * @return Qdrant upsert 原始响应
     */
    public Map<String, Object> upsertPoints(String collectionName, List<Map<String, Object>> points) {
        if (CollectionUtils.isEmpty(points)) {
            throw new DemoException("没有可写入的向量 point");
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("points", points);

        return restClient.put()
                .uri(uriBuilder -> uriBuilder
                        .path("/collections/{collection}/points")
                        .queryParam("wait", true)
                        .build(resolveCollection(collectionName)))
                .body(body)
                .retrieve()
                .body(MAP_TYPE);
    }

    /**
     * 在指定 collection 中执行向量相似度检索。
     *
     * @param collectionName 集合名称
     * @param vector         查询向量
     * @param topK           返回结果数量
     * @param minScore       相似度阈值，可为空
     * @param filter         payload 过滤条件，可为空
     * @return Qdrant search 原始响应
     */
    public Map<String, Object> search(
            String collectionName,
            List<Float> vector,
            int topK,
            Double minScore,
            Map<String, Object> filter
    ) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("vector", vector);
        body.put("limit", topK);
        body.put("with_payload", true);
        body.put("with_vector", false);
        if (minScore != null) {
            body.put("score_threshold", minScore);
        }
        if (!CollectionUtils.isEmpty(filter)) {
            body.put("filter", filter);
        }

        return restClient.post()
                .uri("/collections/{collection}/points/search", resolveCollection(collectionName))
                .body(body)
                .retrieve()
                .body(MAP_TYPE);
    }

    /**
     * 分页浏览 collection 中的 points。
     *
     * @param collectionName 集合名称
     * @param limit          每页数量
     * @param offset         分页偏移量
     * @param withVector     是否返回向量
     * @param filter         payload 过滤条件
     * @return Qdrant scroll 原始响应
     */
    public Map<String, Object> scroll(
            String collectionName,
            int limit,
            Object offset,
            boolean withVector,
            Map<String, Object> filter
    ) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("limit", limit);
        body.put("with_payload", true);
        body.put("with_vector", withVector);
        if (offset != null) {
            body.put("offset", offset);
        }
        if (!CollectionUtils.isEmpty(filter)) {
            body.put("filter", filter);
        }

        return restClient.post()
                .uri("/collections/{collection}/points/scroll", resolveCollection(collectionName))
                .body(body)
                .retrieve()
                .body(MAP_TYPE);
    }

    /**
     * 统计 collection 中满足条件的 point 数量。
     *
     * @param collectionName 集合名称
     * @param filter         payload 过滤条件
     * @param exact          是否精确计数
     * @return Qdrant count 原始响应
     */
    public Map<String, Object> count(String collectionName, Map<String, Object> filter, boolean exact) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("exact", exact);
        if (!CollectionUtils.isEmpty(filter)) {
            body.put("filter", filter);
        }

        return restClient.post()
                .uri("/collections/{collection}/points/count", resolveCollection(collectionName))
                .body(body)
                .retrieve()
                .body(MAP_TYPE);
    }

    /**
     * 按 point ID 列表删除数据。
     *
     * @param collectionName 集合名称
     * @param pointIds       待删除 point ID 列表
     * @return Qdrant 删除响应
     */
    public Map<String, Object> deletePoints(String collectionName, List<String> pointIds) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("points", pointIds);

        return deletePointsBySelector(collectionName, body);
    }

    /**
     * 按 payload 过滤条件批量删除 points。
     *
     * @param collectionName 集合名称
     * @param filter         过滤条件，不能为空
     * @return Qdrant 删除响应
     */
    public Map<String, Object> deleteByFilter(String collectionName, Map<String, Object> filter) {
        if (CollectionUtils.isEmpty(filter)) {
            throw new DemoException("过滤条件为空，为避免误删，请至少提供一个条件");
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("filter", filter);
        return deletePointsBySelector(collectionName, body);
    }

    /**
     * 按 point ID 查询单个 point 详情。
     *
     * @param collectionName 集合名称
     * @param pointId        point ID
     * @return point 详情响应
     */
    public Map<String, Object> getPoint(String collectionName, String pointId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ids", List.of(pointId));
        body.put("with_payload", true);
        body.put("with_vector", false);

        return restClient.post()
                .uri("/collections/{collection}/points", resolveCollection(collectionName))
                .body(body)
                .retrieve()
                .body(MAP_TYPE);
    }

    /**
     * 构造 Qdrant payload filter。
     *
     * <p>规则说明：</p>
     * <ul>
     *     <li>{@code category} 和 {@code metadata.xxx} 放入 {@code must}，表示必须同时满足</li>
     *     <li>{@code tags} 放入 {@code should}，表示命中任意一个标签即可</li>
     * </ul>
     *
     * @param category         分类精确匹配
     * @param tags             标签列表
     * @param metadataFilters  metadata 精确匹配
     * @return Qdrant filter 对象
     */
    public Map<String, Object> buildPayloadFilter(
            String category,
            List<String> tags,
            Map<String, Object> metadataFilters
    ) {
        List<Map<String, Object>> must = new ArrayList<>();
        if (StringUtils.hasText(category)) {
            must.add(match("category", category));
        }
        if (!CollectionUtils.isEmpty(metadataFilters)) {
            metadataFilters.forEach((key, value) -> {
                if (StringUtils.hasText(key) && value != null) {
                    must.add(match("metadata." + key, value));
                }
            });
        }

        List<Map<String, Object>> should = new ArrayList<>();
        if (!CollectionUtils.isEmpty(tags)) {
            tags.stream()
                    .filter(StringUtils::hasText)
                    .distinct()
                    .forEach(tag -> should.add(match("tags", tag)));
        }

        Map<String, Object> filter = new LinkedHashMap<>();
        if (!must.isEmpty()) {
            filter.put("must", must);
        }
        if (!should.isEmpty()) {
            filter.put("should", should);
        }
        return filter;
    }

    /**
     * 调用 Qdrant 通用删除接口。
     *
     * @param collectionName 集合名称
     * @param selector         删除选择器，可为 point id 列表或 filter
     * @return Qdrant 删除响应
     */
    private Map<String, Object> deletePointsBySelector(String collectionName, Map<String, Object> selector) {
        return restClient.post()
                .uri(uriBuilder -> uriBuilder
                        .path("/collections/{collection}/points/delete")
                        .queryParam("wait", true)
                        .build(resolveCollection(collectionName)))
                .body(selector)
                .retrieve()
                .body(MAP_TYPE);
    }

    /**
     * 构造单个 payload 精确匹配条件。
     *
     * @param key   payload 字段名
     * @param value 期望值
     * @return Qdrant match 条件
     */
    private Map<String, Object> match(String key, Object value) {
        Map<String, Object> condition = new LinkedHashMap<>();
        condition.put("key", key);
        condition.put("match", Map.of("value", value));
        return condition;
    }

    /**
     * 解析 collection 名称；若调用方未传值则回退到默认集合。
     */
    private String resolveCollection(String collectionName) {
        return StringUtils.hasText(collectionName) ? collectionName : defaultCollectionName();
    }

    /**
     * 规范化 Qdrant Base URL，去掉末尾斜杠并校验非空。
     */
    private String normalizeBaseUrl(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            throw new DemoException("Qdrant baseUrl 不能为空");
        }
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }
}
