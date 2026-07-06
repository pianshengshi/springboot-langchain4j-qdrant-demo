/**
 * 演示页面前端脚本。
 *
 * 负责：
 * 1. 调用 /api/demo 后端接口
 * 2. 渲染健康状态、检索结果和 RAG 回答
 * 3. 绑定页面表单提交与按钮事件
 */

/** 后端演示 API 的统一前缀 */
const apiBase = "/api/demo";

/** 简化 DOM 查询 */
const $ = (selector) => document.querySelector(selector);

/**
 * 在页面右下角显示临时提示消息。
 *
 * @param {string} message 提示文本
 */
function showToast(message) {
    const toast = $("#toast");
    toast.textContent = message;
    toast.classList.add("show");
    window.setTimeout(() => toast.classList.remove("show"), 2800);
}

/**
 * 将对象格式化为缩进 JSON 字符串，便于在 pre 区域展示。
 *
 * @param {*} value 任意可序列化对象
 * @returns {string} 格式化后的 JSON
 */
function pretty(value) {
    return JSON.stringify(value, null, 2);
}

/**
 * 将表单数据转换为普通对象。
 *
 * @param {HTMLFormElement} form 表单元素
 * @returns {Record<string, string>} 字段名到字段值的映射
 */
function formDataToObject(form) {
    return Object.fromEntries(new FormData(form).entries());
}

/**
 * 将表单中的数字字符串转换为 number；空值返回 null。
 *
 * @param {string|undefined|null} value 原始输入
 * @returns {number|null} 数字或 null
 */
function numberOrNull(value) {
    if (value === undefined || value === null || value === "") {
        return null;
    }
    const parsed = Number(value);
    return Number.isNaN(parsed) ? null : parsed;
}

/**
 * 读取表单中的 checkbox 是否被勾选。
 *
 * @param {HTMLFormElement} form 表单元素
 * @param {string} name checkbox 名称
 * @returns {boolean} 是否勾选
 */
function boolFromForm(form, name) {
    return Boolean(new FormData(form).get(name));
}

/**
 * 将英文逗号分隔的标签字符串解析为数组。
 *
 * @param {string} value 原始标签字符串
 * @returns {string[]} 去空后的标签数组
 */
function splitTags(value) {
    if (!value) {
        return [];
    }
    return value.split(",")
        .map((tag) => tag.trim())
        .filter(Boolean);
}

/**
 * 将 JSON 字符串解析为对象；空字符串时返回空对象。
 *
 * @param {string} value JSON 字符串
 * @param {string} label 字段名称，用于报错提示
 * @returns {object} 解析后的对象
 */
function jsonOrEmpty(value, label) {
    if (!value || !value.trim()) {
        return {};
    }
    try {
        return JSON.parse(value);
    } catch (error) {
        throw new Error(`${label} 不是合法 JSON：${error.message}`);
    }
}

/**
 * 统一封装后端 API 请求。
 *
 * 所有接口都遵循 ApiResult 结构：success / message / data。
 *
 * @param {string} path API 路径
 * @param {RequestInit} options fetch 选项
 * @returns {Promise<*>} 业务 data 字段
 */
async function request(path, options = {}) {
    const response = await fetch(`${apiBase}${path}`, {
        headers: options.body instanceof FormData ? undefined : {"Content-Type": "application/json"},
        ...options
    });

    const payload = await response.json().catch(() => ({success: false, message: "响应不是 JSON"}));
    if (!response.ok || payload.success === false) {
        throw new Error(payload.message || `请求失败：${response.status}`);
    }
    return payload.data;
}

/**
 * 为指定表单绑定 submit 事件，并统一处理按钮 loading 状态。
 *
 * @param {string} selector 表单选择器
 * @param {(form: HTMLFormElement) => Promise<void>} handler 提交处理函数
 */
function bindSubmit(selector, handler) {
    $(selector).addEventListener("submit", async (event) => {
        event.preventDefault();
        const submitButton = event.submitter;
        const originalText = submitButton?.textContent;
        if (submitButton) {
            submitButton.disabled = true;
            submitButton.textContent = "处理中...";
        }
        try {
            await handler(event.target);
        } catch (error) {
            showToast(error.message);
        } finally {
            if (submitButton) {
                submitButton.disabled = false;
                submitButton.textContent = originalText;
            }
        }
    });
}

/**
 * 将对象渲染到指定 pre/output 容器。
 *
 * @param {string} selector 容器选择器
 * @param {*} value 要展示的数据
 */
function renderOutput(selector, value) {
    $(selector).textContent = pretty(value);
}

/**
 * 从 Qdrant 加载集合并填充下拉选择框。
 *
 * @param {string} selectId 下拉框选择器
 * @param {string} defaultCollectionName 配置文件中的默认集合名
 */
async function populateCollectionSelect(selectId, defaultCollectionName) {
    const select = $(selectId);
    if (!select) {
        return;
    }

    const previousValue = select.value;
    try {
        const raw = await request("/collections");
        const collections = (raw?.result?.collections || [])
            .map((item) => item.name)
            .filter(Boolean);

        select.innerHTML = "";

        const defaultOption = document.createElement("option");
        defaultOption.value = "";
        defaultOption.textContent = defaultCollectionName
            ? `默认集合（${defaultCollectionName}）`
            : "默认集合";
        select.appendChild(defaultOption);

        collections.forEach((name) => {
            const option = document.createElement("option");
            option.value = name;
            option.textContent = name;
            select.appendChild(option);
        });

        if (previousValue && [...select.options].some((option) => option.value === previousValue)) {
            select.value = previousValue;
        }
    } catch (error) {
        select.innerHTML = "";
        const fallback = document.createElement("option");
        fallback.value = "";
        fallback.textContent = defaultCollectionName
            ? `默认集合（${defaultCollectionName}）`
            : "默认集合";
        select.appendChild(fallback);
    }
}

/**
 * 刷新页面上所有集合下拉框。
 *
 * @param {string} defaultCollectionName 配置文件中的默认集合名
 */
async function refreshAllCollectionSelects(defaultCollectionName) {
    const selectors = ["#indexCollectionSelect", "#ingestCollectionSelect", "#fileCollectionSelect", "#searchCollectionSelect"];
    for (const selector of selectors) {
        await populateCollectionSelect(selector, defaultCollectionName);
    }
}

/**
 * 刷新页面顶部的健康状态面板。
 */
async function refreshHealth() {
    try {
        const health = await request("/health");
        const badge = $("#statusBadge");
        badge.textContent = health.qdrantReachable && health.dashScopeConfigured ? "服务就绪" : "需要配置";
        badge.className = `badge ${health.qdrantReachable ? (health.dashScopeConfigured ? "ok" : "warn") : "warn"}`;

        $("#healthPanel").innerHTML = [
            ["Qdrant 地址", health.qdrantBaseUrl],
            ["默认集合", health.collectionName],
            ["Qdrant 可达", health.qdrantReachable ? "是" : "否"],
            ["DashScope Key", health.dashScopeConfigured ? "已配置" : "未配置"],
            ["应用", health.application],
            ["提示", health.dashScopeConfigured ? "可调用 embedding/chat" : "请设置 DASHSCOPE_API_KEY"]
        ].map(([key, value]) => `<div class="kv"><strong>${escapeHtml(key)}</strong><span>${escapeHtml(value)}</span></div>`).join("");

        await refreshAllCollectionSelects(health.collectionName);
    } catch (error) {
        $("#statusBadge").textContent = "检测失败";
        $("#statusBadge").className = "badge warn";
        showToast(error.message);
    }
}

/**
 * 对 HTML 特殊字符进行转义，避免 XSS。
 *
 * @param {*} value 原始文本
 * @returns {string} 转义后的安全文本
 */
function escapeHtml(value) {
    return String(value ?? "")
        .replaceAll("&", "&amp;")
        .replaceAll("<", "&lt;")
        .replaceAll(">", "&gt;")
        .replaceAll('"', "&quot;")
        .replaceAll("'", "&#039;");
}

/**
 * 渲染语义检索结果列表。
 *
 * @param {Array<object>} hits 检索命中结果
 */
function renderHits(hits) {
    const container = $("#searchResults");
    if (!hits.length) {
        container.innerHTML = "<p class='hint'>没有检索到结果。</p>";
        return;
    }

    container.innerHTML = hits.map((hit) => `
        <article class="hit">
            <header>
                <strong>${escapeHtml(hit.title || "未命名片段")}</strong>
                <span>score=${Number(hit.score).toFixed(4)}</span>
            </header>
            <p>${escapeHtml(hit.text)}</p>
            <div class="tag-list">
                <span class="tag">id: ${escapeHtml(hit.id)}</span>
                <span class="tag">category: ${escapeHtml(hit.category)}</span>
                ${(hit.tags || []).map((tag) => `<span class="tag">${escapeHtml(tag)}</span>`).join("")}
            </div>
        </article>
    `).join("");
}

/**
 * 渲染 RAG 问答结果，包括模型回答和引用片段摘要。
 *
 * @param {{answer: string, references: Array<object>}} data RAG 响应
 */
function renderRag(data) {
    const refs = (data.references || []).map((hit, index) =>
        `[${index + 1}] ${hit.title} score=${Number(hit.score).toFixed(4)} id=${hit.id}`
    ).join("\n");
    $("#ragAnswer").textContent = `${data.answer}\n\n参考片段：\n${refs || "无"}`;
}

/** 集合管理表单：创建或重建 Qdrant collection */
bindSubmit("#collectionForm", async (form) => {
    const values = formDataToObject(form);
    const data = await request("/collections", {
        method: "PUT",
        body: JSON.stringify({
            collectionName: values.collectionName || null,
            vectorSize: numberOrNull(values.vectorSize),
            distance: values.distance,
            recreate: boolFromForm(form, "recreate")
        })
    });
    renderOutput("#collectionOutput", data);
    showToast("集合创建完成");
    await refreshAllCollectionSelects(data.collectionName);
});

/** Payload 索引表单：为指定集合的常用过滤字段创建索引 */
bindSubmit("#indexForm", async (form) => {
    const values = formDataToObject(form);
    const data = await request("/collections/payload-index", {
        method: "POST",
        body: JSON.stringify({
            collectionName: values.collectionName || null,
            fieldName: values.fieldName,
            fieldSchema: values.fieldSchema
        })
    });
    renderOutput("#indexOutput", data);
    showToast("索引创建完成");
});

/** 文本入库表单：切分、向量化并写入 Qdrant */
bindSubmit("#ingestForm", async (form) => {
    const values = formDataToObject(form);
    const data = await request("/documents", {
        method: "POST",
        body: JSON.stringify({
            collectionName: values.collectionName || null,
            title: values.title,
            text: values.text,
            source: values.source,
            category: values.category,
            tags: splitTags(values.tags),
            metadata: jsonOrEmpty(values.metadata, "Metadata")
        })
    });
    renderOutput("#ingestOutput", data);
    showToast("文档写入完成");
});

/** 文件入库表单：上传 UTF-8 文本文件并写入 Qdrant */
bindSubmit("#fileForm", async (form) => {
    const body = new FormData(form);
    const data = await request("/documents/file", {
        method: "POST",
        body
    });
    renderOutput("#fileOutput", data);
    showToast("文件写入完成");
});

/** 语义检索表单：支持 TopK、分数阈值和 payload 过滤 */
bindSubmit("#searchForm", async (form) => {
    const values = formDataToObject(form);
    const hits = await request("/search", {
        method: "POST",
        body: JSON.stringify({
            collectionName: values.collectionName || null,
            query: values.query,
            topK: numberOrNull(values.topK) || 5,
            minScore: numberOrNull(values.minScore),
            category: values.category || null,
            tags: splitTags(values.tags),
            metadataFilters: jsonOrEmpty(values.metadataFilters, "Metadata 过滤")
        })
    });
    renderHits(hits);
    showToast(`检索到 ${hits.length} 条结果`);
});

/** RAG 问答表单：先检索 Qdrant，再调用 DashScope 生成回答 */
bindSubmit("#ragForm", async (form) => {
    const values = formDataToObject(form);
    const data = await request("/rag/ask", {
        method: "POST",
        body: JSON.stringify({
            question: values.question,
            topK: numberOrNull(values.topK) || 5,
            category: values.category || null,
            tags: [],
            systemPrompt: values.systemPrompt || null
        })
    });
    renderRag(data);
    showToast("RAG 问答完成");
});

/** Scroll 表单：分页浏览 Qdrant points */
bindSubmit("#scrollForm", async (form) => {
    const values = formDataToObject(form);
    const data = await request("/points/scroll", {
        method: "POST",
        body: JSON.stringify({
            limit: numberOrNull(values.limit) || 10,
            offset: values.offset || null,
            withVector: boolFromForm(form, "withVector"),
            category: values.category || null,
            tags: splitTags(values.tags)
        })
    });
    renderOutput("#scrollOutput", data);
});

/** Point 查询表单：按 ID 查看单个 point 详情 */
bindSubmit("#pointForm", async (form) => {
    const {pointId} = formDataToObject(form);
    if (!pointId) {
        throw new Error("请填写 Point ID");
    }
    const data = await request(`/points/${encodeURIComponent(pointId)}`);
    renderOutput("#pointOutput", data);
});

/** 按 ID 删除 points */
bindSubmit("#deleteForm", async (form) => {
    const values = formDataToObject(form);
    const pointIds = splitTags(values.pointIds);
    if (!pointIds.length) {
        throw new Error("请填写至少一个 Point ID");
    }
    const data = await request("/points/delete", {
        method: "POST",
        body: JSON.stringify({pointIds})
    });
    renderOutput("#pointOutput", data);
    showToast("删除请求已提交");
});

/** 按 payload 过滤条件批量删除 points */
bindSubmit("#deleteFilterForm", async (form) => {
    const values = formDataToObject(form);
    if (!values.category && !values.tags) {
        throw new Error("请至少填写分类或标签，避免误删");
    }
    const data = await request("/points/delete-by-filter", {
        method: "POST",
        body: JSON.stringify({
            category: values.category || null,
            tags: splitTags(values.tags),
            metadataFilters: {}
        })
    });
    renderOutput("#pointOutput", data);
    showToast("按过滤条件删除请求已提交");
});

/** 刷新健康状态按钮 */
$("#refreshHealthBtn").addEventListener("click", refreshHealth);

/** 列出所有 Qdrant collection */
$("#listCollectionsBtn").addEventListener("click", async () => {
    try {
        renderOutput("#collectionOutput", await request("/collections"));
    } catch (error) {
        showToast(error.message);
    }
});

/** 查看当前默认 collection 详情 */
$("#currentCollectionBtn").addEventListener("click", async () => {
    try {
        renderOutput("#collectionOutput", await request("/collections/current"));
    } catch (error) {
        showToast(error.message);
    }
});

/** 一键写入示例文档数据 */
$("#sampleDataBtn").addEventListener("click", async () => {
    try {
        const collectionName = $("#ingestCollectionSelect")?.value || null;
        const data = await request("/sample-data", {
            method: "POST",
            body: JSON.stringify({count: 6, collectionName: collectionName || null})
        });
        renderOutput("#ingestOutput", data);
        showToast("示例数据写入完成");
    } catch (error) {
        showToast(error.message);
    }
});

/** 统计当前 collection 中的 point 数量 */
$("#countBtn").addEventListener("click", async () => {
    try {
        const data = await request("/points/count", {
            method: "POST",
            body: JSON.stringify({exact: true})
        });
        renderOutput("#scrollOutput", data);
    } catch (error) {
        showToast(error.message);
    }
});

/** 页面加载完成后立即刷新一次健康状态 */
refreshHealth();
