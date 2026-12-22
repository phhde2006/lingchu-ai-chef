# 「灵厨 (LingChu)」AI 识材荐菜应用技术规范（v1.5.0）

## 1. 系统架构与运行环境
- **项目结构**：独立前后端一体仓库（`android/`、`backend/`、`contracts/`、`docs/`）
- **后端**：Python 3.12 + `uv` + FastAPI（默认监听 `18790` 端口）
- **模型网关**：运行时动态读取 `~/.codex/config.toml` 中 `[model_providers.custom]` 的 `base_url` 与 `experimental_bearer_token`（并支持环境变量 `AI_CHEF_BASE_URL` / `AI_CHEF_API_KEY` 覆盖）。
  - 严禁将密钥硬编码在代码、日志、测试输出或文档中。
  - 默认模型 `gpt-6.2-sol`，默认推理强度 `medium`。启动前可用 `AI_CHEF_MODEL` 和 `AI_CHEF_REASONING_EFFORT` 覆盖。
  - 多模态限制：`supports_image_detail_original = false`，调用 `input_image` 时**严禁传 `"detail": "original"`**。

## 2. 后端使用的 `/responses` 协议约束（重要）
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

### 3.1.1 `GET /api/v1/ready`

按业务接口核验访问口令和模型配置。成功返回 `status=ready`，不会向模型发送请求。访问被拒时返回 401 或 403，缺少有效配置时返回 503。客户端遇到旧后端的 404 才回退至 `/healthz` 作为存活提示。启用 `AI_CHEF_REQUIRE_TOKEN=1` 时，回环请求也要带 `X-Chef-Token`。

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
  2. 主料匹配率按 `已备主料数 × 100 / 全部主料数` 四舍五入计算。常备品不进分子或分母。未命中任何主料的候选剔除。可识别的步骤漏料会补入核对范围。优先按缺料少、主料覆盖率高、已备主料多排序。
  3. 用户指定的时间和设备作为约束。一人快手最多 15 分钟。空厨具列表不限制设备。一荤一素、两菜一汤按角色选择，未凑齐时在 `notice` 中说明。接口最多返回 3 道，手机本地跟做卡可展示最多 10 道。
  4. 本地入口的「再买一样」要求正好缺一种主料，联网的补料解锁模式可缺一至两种。数量仅供备菜参考。接口返回的参考标签由代码按当次召回的菜名与主料建立关联。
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
      "match_percent": 50,
      "matched_ingredients": ["鸡蛋"],
      "missing_ingredients": ["西红柿"],
      "substitutions": [],
      "steps": [
        { "id": 1, "title": "备菜打蛋", "instruction": "西红柿切块，鸡蛋打散加少许温水。", "tip": "加一勺温水炒出来更嫩滑", "timer_seconds": null },
        { "id": 2, "title": "滑炒鸡蛋", "instruction": "热锅凉油下蛋液，滑炒45秒后盛出。西红柿炒出汁，鸡蛋回锅炒至蛋液凝固。", "tip": "中大火快炒约45秒即可", "timer_seconds": 45 }
      ]
    }
  ],
  "notice": "",
  "request_id": "..."
}
```

### 3.3.1 搜菜与补全

1. `POST /api/v1/recipes/search/ideas` 接收 `DishSearchRequest`。传 `query`（去空格后非空，输入不超过 80 字符）、`profile`、可空的 `ingredients`（至多 40 项）和 `taste_preferences`（至多 20 项）。响应带 `request_id` 与 `ideas`。每个候选包含 `title`、`main`、`method`、`reason`。最多 5 项。
2. `POST /api/v1/recipes/search/generate` 接收 `search`（上一步的请求）和 `ideas`（1 至 3 项）。返回 `RecommendResponse`。同批候选按标题唯一，生成结果的 `id` 和 `title` 都使用该标题。手机复核后才转为本地卡片编号。模型给出的匹配分和来源不直接展示。
3. 独立于 `/recommend` 的食材命中门槛，仍执行档案与厨具时长检查。该功能需要同步升级本地后端。默认保留离线查找，后端缺失或网络中断时，不丢失已找到的本地卡片。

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

## 4. 安卓本地数据

- `home-recipes.json` 提供 272 道可跟做配方，`recipes_kb.json` 提供 610 条检索摘要。摘要不直接当作跟做步骤。
- 购物量与食材库存分开。客户端推荐只传食材名，旧记录的数量可保留。主料按种类核对，`portion-guide.json` 仅为配方展示提供参考量。两个网关共用 `recipeAmountPrompt`。
- 纯字母检索匹配主名全拼和首字母的前缀，或别名的完整全拼和首字母。图片 ID 只用来加载资源。
- `StepDuration` 识别同一动作中的小时、分钟和秒。步骤内明确时长优先，其次采用有效的 `timer_seconds`。多段、区间和含糊表达不自动取值。没有预设计时的步骤可手动设时，支持 1 秒至 4 小时，秒数为 0 到 59。临时计时按菜谱与步骤隔离，不改写原菜谱或收藏。保存计时使用设备开机次数与单调时钟。进程结束期间无法保障响铃。
- 直连与后端在 AI 定制和搜菜补全中共用 `recipeStepPrompt` 与 `recipeAmountPrompt`。按家常菜格式输出 3 至 5 步，标明动作、火候、操作和判断提示。需要控时的菜明确给出计时起点和一致的秒数。纯备料、即食及依包装设时的步骤保留空值。
- `ConnectionSnapshots` 只在整套加密配置写入后发布变更。读失败暂停写入。旧凭据文件不作为新配置失败时的回退源。
- 展柜最多 60 条，导出 ZIP 内含 `recipes.json` 与可读取的 `photos/*.jpg`。不会删除原始记录，缺失照片在界面提示。
