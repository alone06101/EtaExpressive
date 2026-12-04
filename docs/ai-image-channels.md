# AI 生图渠道配置（现状与路线）

本仓生图走 AgentImageGenerationClient：默认 POST 到 baseUrl + /images/generations（OpenAI Images 协议），
支持自定义 endpoint、自定义 body、自定义 header，并按模型名套用 Grok 尺寸档。

## 一、六渠道落点

| 渠道 | 协议 | 现状 |
|---|---|---|
| OpenAI（及兼容中转） | Images generations | 直接可用 |
| xAI Grok Imagine | Images generations + grok_verified_size | 直接可用（自动套尺寸档） |
| 火山方舟 Seedream | Images generations（OpenAI 兼容） | 直接可用，填方舟 baseUrl 与模型名 |
| 硅基流动 SiliconFlow | Images generations（OpenAI 兼容） | 直接可用 |
| Google Gemini（AI Studio） | generateContent | 需新端点类型（GEMINI_IMAGE） |
| Google Vertex AI（Imagen/Gemini 图像） | generateContent | 需新端点类型 + 服务账号鉴权 |
| 阿里云百炼 Qwen-Image | multimodal-generation（非 Images 协议） | 需新端点类型（QWEN_MULTIMODAL） |

## 二、直接可用的四个（无需改代码）

配置方式：把 baseUrl 指向对应渠道，模型名按渠道要求填。

    Seedream:    baseUrl = https://ark.cn-beijing.volces.com/api/v3
                 model   = doubao-seedream-3-0-t2i-250415
    硅基流动:     baseUrl = https://api.siliconflow.cn/v1
                 model   = Kwai-Kolors/Kolors
    Grok:        baseUrl = https://api.x.ai/v1
                 model   = grok-2-image-1212
    OpenAI:      baseUrl = https://api.openai.com/v1
                 model   = gpt-image-1

尺寸/比例通过生图选项传，或用 eta_image_config 覆盖。

## 三、需要新端点类型的三家

它们不走 /images/generations，硬塞会被 Plan 的路径校验拦下（提示配置 Images 基础地址）：

| 需要做的 | 说明 |
|---|---|
| 新增 EndpointKind | GEMINI_IMAGE 与 QWEN_MULTIMODAL，Plan.url 按类型拼路径 |
| 请求体映射 | Gemini: contents + generationConfig.responseModalities；Qwen: input.messages |
| 响应解析 | Gemini: candidates[].content.parts[].inlineData；Qwen: output.choices[].message.content[].image |
| 鉴权 | Gemini AI Studio 用 key 查询参数；Vertex 用 Bearer access token（见 docs/vertex-ai-via-openai-compat.md） |

预计增量：每个渠道约 120–160 行（Plan 分支 + body/解析 + 单测），不涉及数据层与数据库。

## 四、已铺的基础

- ProviderUrls 增加 qwenMultimodalGenerationUrl / geminiInteractionsUrl /
  vertexGenerateContentUrl / isOfficialVertexBaseUrl
- data/model/GeminiSettings 提供 GeminiEndpointMode 与 Vertex 常量

后续实现新端点类型时直接复用以上构造器。
