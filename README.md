# Spring Boot + LangChain4j + Qdrant Demo

这是一个完整的 Qdrant 向量数据库功能演示项目，后端使用 Spring Boot，模型接入 LangChain4j + DashScope，向量数据库使用 Qdrant，前端页面内置在 Spring Boot 静态资源中。

## 功能清单

- Qdrant collection 创建、重建、查看、删除。
- Payload 索引创建，例如 `category`、`tags`、`createdAt`。
- 手动文本入库、UTF-8 文本文件上传入库、示例数据一键写入。
- DashScope embedding 生成向量，并写入 Qdrant point。
- TopK 语义检索、分数阈值、分类过滤、标签过滤、metadata 精确过滤。
- Qdrant scroll 浏览、count 统计、按 point ID 查询、按 ID 删除、按过滤条件删除。
- RAG 问答：先检索 Qdrant，再把召回片段交给 DashScope ChatModel 生成回答。
- Swagger UI 接口文档。

## 环境要求

- JDK 17+
- Maven 3.9+
- Docker 或本地 Qdrant
- DashScope API Key

> 当前项目使用 Spring Boot 3，需要 JDK 17 或更高版本。`DASHSCOPE_API_KEY` 不会写入配置文件，请通过环境变量提供。

## 快速启动

1. 启动 Qdrant：

```powershell
docker compose up -d
```

2. 配置 DashScope API Key：

```powershell
$env:DASHSCOPE_API_KEY="你的 DashScope API Key"
```

3. 启动 Spring Boot：

```powershell
mvn spring-boot:run
```

4. 打开页面：

- 演示台：[http://localhost:8080](http://localhost:8080)
- Swagger UI：[http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html)
- Qdrant UI：[http://localhost:6333/dashboard](http://localhost:6333/dashboard)

## 推荐演示流程

1. 在页面顶部确认 Qdrant 可达、DashScope Key 已配置。
2. 在“集合管理”中创建或重建默认集合，默认维度为 `1024`，距离函数为 `Cosine`。
3. 在“Payload 索引”中为 `category` 创建 `keyword` 索引，可继续为 `tags` 创建 `keyword` 索引。
4. 点击“写入示例数据”，或在“文档入库”中写入自定义文本。
5. 在“语义检索”中输入问题，尝试分类、标签和 metadata 过滤。
6. 在“RAG 问答”中提出自然语言问题，查看模型回答和引用片段。
7. 在“Point 浏览与统计”中执行 scroll、count。
8. 在“Point 查询与删除”中按 ID 或过滤条件删除数据。

## 关键配置

配置文件位于 `src/main/resources/application.yml`。

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `SERVER_PORT` | `8080` | Spring Boot 端口 |
| `QDRANT_BASE_URL` | `http://localhost:6333` | Qdrant REST 地址 |
| `QDRANT_COLLECTION` | `qdrant_demo_documents` | 默认 collection |
| `QDRANT_VECTOR_SIZE` | `1024` | Qdrant 向量维度 |
| `QDRANT_DISTANCE` | `Cosine` | 距离函数 |
| `DASHSCOPE_API_KEY` | 空 | DashScope API Key |
| `DASHSCOPE_EMBEDDING_MODEL` | `text-embedding-v3` | DashScope embedding 模型 |
| `DASHSCOPE_EMBEDDING_DIMENSION` | `1024` | embedding 输出维度 |
| `DASHSCOPE_CHAT_MODEL` | `qwen-plus` | DashScope chat 模型 |
| `DEMO_CHUNK_SIZE` | `800` | 文档切分大小 |
| `DEMO_CHUNK_OVERLAP` | `120` | 文档切分重叠长度 |

## API 示例

创建集合：

```powershell
Invoke-RestMethod -Method Put -Uri http://localhost:8080/api/demo/collections -ContentType "application/json" -Body '{"recreate":true,"vectorSize":1024,"distance":"Cosine"}'
```

写入文本：

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/demo/documents -ContentType "application/json" -Body '{"title":"Qdrant 简介","text":"Qdrant 是一个向量数据库，支持相似度搜索和 payload 过滤。","category":"qdrant","tags":["demo"]}'
```

语义检索：

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/demo/search -ContentType "application/json" -Body '{"query":"payload filter 有什么作用？","topK":5}'
```

RAG 问答：

```powershell
Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/demo/rag/ask -ContentType "application/json" -Body '{"question":"Qdrant 中 point 和 payload 是什么？","topK":5}'
```

## 项目结构

```text
.
├── docker-compose.yml
├── pom.xml
├── src/main/java/com/example/qdrantdemo
│   ├── QdrantDemoApplication.java
│   ├── common
│   ├── config
│   ├── controller
│   ├── dto
│   └── service
└── src/main/resources
    ├── application.yml
    └── static
        ├── app.js
        ├── index.html
        └── styles.css
```

## 常见问题

### 未配置 `DASHSCOPE_API_KEY`

应用仍可启动，集合管理、健康检查等功能可用。但文本入库、语义检索和 RAG 问答需要调用 DashScope，会返回明确错误提示。

### 向量维度不匹配

Qdrant collection 的 vector size 必须与 DashScope embedding 输出维度一致。默认配置使用 `text-embedding-v3` 和 `1024` 维。如果修改 `DASHSCOPE_EMBEDDING_DIMENSION`，请同步重建 collection。

### Qdrant 无法访问

确认 Docker 容器正在运行：

```powershell
docker ps
```

如果端口冲突，可修改 `docker-compose.yml` 或 `QDRANT_BASE_URL`。
