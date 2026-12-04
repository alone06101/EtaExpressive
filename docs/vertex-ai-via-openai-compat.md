# 用 Vertex AI 接入 Gemini（OpenAI 兼容通路）

本仓的模型协议只有三种：Chat Completions、Responses、Anthropic Messages。
Vertex AI 的 Gemini 可以通过它的 **OpenAI 兼容端点**直接走 Chat Completions 通路，
不需要新增协议实现，也不需要改代码。

## 一、端点与参数

| 项 | 值 |
|---|---|
| Provider 类型 | OpenAI 兼容（Chat Completions） |
| Base URL | https://LOCATION-aiplatform.googleapis.com/v1beta1/projects/PROJECT/locations/LOCATION/endpoints/openapi |
| API Key | Google Cloud 的 OAuth access token（不是 API Key） |
| 模型名 | google/gemini-2.5-pro（按你的 Vertex 模型广场实际名称填） |

把 LOCATION 换成区域（如 us-central1），PROJECT 换成你的项目 ID。
Eta 会自动在该 baseUrl 后追加 /chat/completions，与 Google 官方路径一致。

## 二、拿 access token

安装了 gcloud CLI 并登录后：

    gcloud auth print-access-token

把输出的字符串整段填到「API Key」里。Eta 会以 Authorization: Bearer 头发出，
这正是 Vertex OpenAI 兼容端点要求的鉴权方式。

## 三、验证

配置好之后在对话里发一句话即可。若返回 401，通常是：

- token 过期（默认 1 小时），重新 print-access-token 并更新；
- 项目没有启用 Vertex AI API；
- 该区域没有你填的模型。

## 四、这个方案的边界

| 限制 | 说明 |
|---|---|
| token 有效期 | 约 1 小时，需手动刷新；长期使用建议自建代理网关或用服务账号自动换取 |
| 模型名 | 必须与 Vertex 模型广场一致，写错会 404 |
| 流式与工具 | 走标准 Chat Completions，工具调用与流式都可用；Gemini 专属字段（thinkingConfig 等）需通过自定义 body 下发 |

## 五、想要「原生 Vertex」还差什么

原生接入需要新增第四个协议实现（EndpointKind 加 GEMINI_VERTEX）：

1. 请求体：contents + systemInstruction + tools.functionDeclarations + generationConfig；
2. 响应体：candidates[].content.parts[]（文本与 functionCall）；
3. 流式：streamGenerateContent?alt=sse；
4. 鉴权：服务账号 JSON 签 JWT 换 access token，并在本地加密缓存（可复用 ProviderSecretCipher）；
5. 设置页：导入服务账号 JSON、选择 project/location。

工作量约 600–800 行，且需要真实 GCP 服务账号才能验证。当前建议先用上面的兼容通路。
