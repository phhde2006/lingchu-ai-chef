# 「灵厨 (LingChu)」AI 识材荐菜应用技术规范（v1.0）

## 1. 系统架构与运行环境
- **项目结构**：独立前后端一体仓库（`android/`、`backend/`、`contracts/`、`docs/`）
- **后端**：Python 3.12 + `uv` + FastAPI（默认监听 `18790` 端口）
- **模型网关**：运行时动态读取 `~/.codex/config.toml` 中 `[model_providers.custom]` 的 `base_url` 与 `experimental_bearer_token`（并支持环境变量 `AI_CHEF_BASE_URL` / `AI_CHEF_API_KEY` 覆盖）。
  - 严禁将密钥硬编码在代码、日志、测试输出或文档中。
  - 固定调用模型：`gpt-6.2-sol`，固定推理强度：`reasoning: {"effort": "medium"}`。
  - 多模态限制：`supports_image_detail_original = false`，调用 `input_image` 时**严禁传 `"detail": "original"`**。

## 2. 已实测的 `/responses` 协议约束（重要）
1. **请求体**：
   - `model`: `"gpt-6.2-sol"`
   - `reasoning`: `{"effort": "medium"}`
   - 多模态 `input`：`[{"role": "user", "content": [{"type": "input_text", "text": "..."}, {"type": "input_image", "image_url": "data:image/jpeg;base64,..."}]}]`
2. **结构化 JSON 输出 (`text.format`)**：
   - 使用 `{"type": "json_schema", "name": "...", "strict": true, "schema": {...}}`。
   - `strict: true` 要求 Schema 中**每一个 `object` 层级都必须有 `"additionalProperties": false`，且所有属性名都必须列入 `"required"` 数组**。可选字段必须写成 `{"type": ["integer", "null"]}`（或 `["string", "null"]`）并依然放在 `required` 中。
3. **非流式响应提取**：
   - 响应 `output` 数组中第 0 项通常是 `{"type": "reasoning", ...}`，正文在 `type == "message"` 项中。必须遍历 `output` 找到 `item["type"] == "message"`，再提取 `part["type"] == "output_text"` 的 `text`。
4. **SSE 流式响应**：
   - 请求设置 `"stream": true`（不传 `json_schema`）。
   - 上游增量事件为 `event: response.output_text.delta`，其 `data` JSON 中取 `delta` 字段；结束事件为 `event: response.completed`；错误事件为 `event: response.failed` 或 `event: error`。

## 3. 后端 API 接口契约（端口 `18790`）

所有接口均由中间件生成 `request_id`（UUID 短串或 hex）。普通接口及流建立前的错误统一返回：
```json
{
  "error": { "code": "...", "message": "...", "retryable": true },
  "request_id": "..."
}
```

### 3.1 `GET /healthz`
不调用上游模型，返回：
```json
{
  "status": "ok",
  "service": "lingchu-backend",
  "model": "gpt-6.2-sol",
  "reasoning_effort": "medium"
}
```

### 3.2 `POST /api/v1/ingredients/recognize`
- 请求：`multipart/form-data`，字段名 `image`。
- 后端处理：Pillow 校验真实图片格式、`ImageOps.exif_transpose` 纠正方向、转 RGB、等比缩放至长边 `<= 1280px`、保存为 JPEG（quality=82）转 Base64。若文件无效或非图片返回 `400` 统一错误格式。
- 响应（未识别到食材时返回 `200` 及空数组）：
```json
{
  "items": [
    { "name": "西红柿", "category": "蔬菜", "needs_review": false }
  ],
  "request_id": "..."
}
```

### 3.3 `POST /api/v1/recipes/recommend`
- 请求：
```json
{
  "ingredients": [{ "name": "鸡蛋", "amount": "3个" }],
  "profile": {
    "allergens": ["花生"],
    "excluded_foods": ["香菜"],
    "spice_level": "微辣",
    "cuisines": ["家常菜"],
    "goals": ["高蛋白"],
    "equipment": ["炒锅", "空气炸锅"],
    "max_minutes": 30
  }
}
```
- 后端安全与程序化计算（`safety.py`）：
  1. **过敏原与忌口硬过滤**：对每道菜的 `title`、`summary`、`matched_ingredients`、`missing_ingredients`、`steps`（含 `title`、`instruction`、`tip`）做归一化包含/别名检测，命中 `allergens` 或 `excluded_foods` 的整道菜直接剔除；对 `substitutions` 中的 `substitute` 和 `note` 同样检测，命中者剔除该条替代方案。
  2. **程序化匹配率**：不采信模型自报分数，严格按 `round(100 * len(matched_ingredients) / max(1, len(matched_ingredients) + len(missing_ingredients)))` 重算 `match_percent` 并按匹配率降序排列，最多返回 3 道。
- 响应：
```json
{
  "recipes": [
    {
      "id": "r1",
      "title": "西红柿滑炒鸡蛋",
      "summary": "酸甜下饭，10分钟快手家常菜",
      "cook_minutes": 10,
      "difficulty": "简单",
      "equipment_used": ["炒锅"],
      "calories_kcal": 280,
      "match_percent": 100,
      "matched_ingredients": ["鸡蛋", "西红柿"],
      "missing_ingredients": ["小葱"],
      "substitutions": [
        { "missing": "小葱", "substitute": "蒜苗或省略", "note": "仅作点缀增香" }
      ],
      "steps": [
        { "id": 1, "title": "备菜打蛋", "instruction": "西红柿切块，鸡蛋打散加少许温水。", "tip": "加一勺温水炒出来更嫩滑", "timer_seconds": null },
        { "id": 2, "title": "滑炒鸡蛋", "instruction": "热锅凉油下蛋液，定型后盛出。", "tip": "中大火快炒约45秒即可", "timer_seconds": 45 }
      ]
    }
  ],
  "request_id": "..."
}
```

### 3.4 `POST /api/v1/chef/ask` 与 `POST /api/v1/chef/ask/stream`
- 请求：
```json
{
  "question": "家里没有料酒用什么代替？",
  "recipe": { "...可选当前菜谱对象..." },
  "step_id": 2,
  "history": [{ "role": "user", "content": "..." }],
  "profile": { "...可选用户档案..." }
}
```
- `ask` 响应：`{"answer": "...", "request_id": "..."}`
- `ask/stream` 响应（`text/event-stream`）：
  - `event: delta` / `data: {"text": "..."}`
  - `event: done` / `data: {"request_id": "..."}`
  - `event: error` / `data: {"code": "...", "message": "...", "retryable": true}`
  - 客户端断开连接时必须立即取消/关闭上游 `httpx` 流请求。
