# LangChain4j Study

一个基于 Spring Boot + LangChain4j 的学习项目，用来串起大模型聊天、流式输出、工具调用、聊天记忆和 Redis 持久化多会话。

## 功能

- 基础聊天接口，使用 LangChain4j AI Services 组织模型调用。
- SSE 流式输出，前端逐字展示模型回答。
- ChatMemory 记忆能力，按会话读取最近 N 条消息作为上下文。
- Redis 持久化消息历史和会话元数据。
- 多会话切换、会话软删除、历史消息恢复。
- 工具调用示例：
  - 日期时间工具
  - 和风天气工具
- 终端日志观察：
  - 用户问题
  - 调用记忆消息
  - 模型回答
  - LLM 调用的工具和参数
  - 工具返回数据
- Vue 3 前端页面，包含会话列表、聊天区、流式等待动画和基础视觉样式。

## 技术栈

- Java 21
- Spring Boot 3.4.4
- LangChain4j 1.13.0
- LangChain4j OpenAI Spring Boot Starter 1.13.0-beta23
- Redis
- Vue 3
- Vite

## 配置

项目从根目录 `.env` 读取环境变量：

```properties
OPENAI_API_KEY=
OPENAI_BASE_URL=https://dashscope.aliyuncs.com/compatible-mode/v1
OPENAI_MODEL=qwen-plus
OPENAI_TIMEOUT=60s
OPENAI_LOG_REQUESTS=false
OPENAI_LOG_RESPONSES=false

REDIS_HOST=localhost
REDIS_PORT=6379
REDIS_PASSWORD=
REDIS_DATABASE=0

CHAT_MEMORY_MAX_MESSAGES=10
CHAT_INPUT_MAX_LENGTH=4000
CHAT_LOG_MAX_LENGTH=1000

HEFENG_API_KEY=
HEFENG_API_BASE_URL=
HEFENG_KEY_ID=
HEFENG_PROJECT_ID=
HEFENG_PRIVATE_KEY=
HEFENG_JWT_EXPIRE_SECONDS=900
HEFENG_WEATHER_BASE_URL=https://devapi.qweather.com
HEFENG_GEO_BASE_URL=https://geoapi.qweather.com
HEFENG_LANG=zh
HEFENG_UNIT=m
```

说明：

- `.env` 已加入 `.gitignore`，不要提交真实密钥。
- OpenAI 配置使用兼容 OpenAI API 的字段名，也可以指向 DashScope 兼容模式。
- Redis 老版本不需要 username，当前配置只使用 host、port、password、database。
- 和风天气优先使用 JWT 配置；没有 JWT 配置时可退回 API Key。

## 启动

先确保 Redis 已启动，然后在项目根目录运行：

```powershell
.\mvnw.cmd spring-boot:run
```

访问：

```text
http://localhost:8080/
```

前端源码在 `frontend/` 下。如果需要单独开发前端：

```powershell
cd frontend
npm install
npm run dev
```

构建前端并写入 Spring Boot 静态目录：

```powershell
cd frontend
npm run build
cd ..
.\mvnw.cmd process-resources
```

## 接口

创建会话：

```http
POST /ai/conversations
```

会话列表：

```http
GET /ai/conversations
```

会话消息：

```http
GET /ai/conversations/{conversationId}/messages
```

软删除会话：

```http
POST /ai/conversations/{conversationId}/archive
```

清空会话消息：

```http
POST /ai/conversations/{conversationId}/clear
```

流式聊天：

```http
GET /ai/chat?conversationId={conversationId}&message={message}
```

前端不会把 `conversationId` 暴露为可编辑输入框，但聊天请求仍会携带它，后端用它定位会话记忆。

## Redis 数据结构

会话索引：

```text
chat:conversations
```

类型：ZSet  
score：`updatedAt` 时间戳  
value：`conversationId`

会话元数据：

```text
chat:conversation:{conversationId}:meta
```

类型：Hash  
字段包含 `title`、`createdAt`、`updatedAt`、`lastMessagePreview`、`messageCount`、`archived`。

会话消息：

```text
chat:conversation:{conversationId}:messages
```

类型：List  
每条消息是 JSON，存储 `StoredChatMessage`，包括用户消息、AI 消息、工具调用和工具执行结果。

## 记忆链路

当前项目把“完整历史”和“模型记忆”分开理解：

- 完整历史：Redis List 中的全量消息，用于前端展示和后续复盘。
- 模型记忆：每次调用模型前，从 Redis List 尾部读取最近 `CHAT_MEMORY_MAX_MESSAGES` 条消息。

核心类：

- `ChatAssistant`：AI Services 接口。
- `AiServiceConfig`：组装模型、记忆和工具。
- `PersistentChatMemory`：实现 LangChain4j `ChatMemory`。
- `ChatMessageStore`：消息存储抽象。
- `RedisChatMessageStore`：Redis 消息存储实现。
- `ConversationStore`：会话元数据抽象。
- `RedisConversationStore`：Redis 会话元数据实现。

## 注意事项

- 本项目是学习项目，没有用户体系；`conversationId` 只做存在性校验，还没有和用户身份绑定。
- 前端头像使用 DiceBear 外链 SVG，离线环境下可能无法加载头像。
- 当前删除会话是软归档，不会物理删除 Redis 消息。
- 日志会打印模型调用链路，但会对长文本做截断和简单脱敏。
