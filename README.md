# LangChain4j Study

一个基于 Spring Boot 和 LangChain4j 的学习项目，主要用于实践大模型聊天、流式响应、工具调用和会话记忆。

## 功能简介

- 基于 LangChain4j AI Services 调用大模型
- 支持 SSE 流式输出
- 支持多会话聊天和历史消息恢复
- 使用 Redis 保存会话与消息记录
- 提供日期时间、天气查询等工具调用示例
- 提供 Vue 3 前端聊天页面

## 技术栈

- Java 21
- Spring Boot 3
- LangChain4j
- Redis
- Vue 3
- Vite

## 本地运行

项目依赖本地环境变量和 Redis。运行前请在项目根目录创建 `.env` 文件，并按自己的环境配置大模型、Redis 和天气服务相关参数。

后端启动：

```powershell
.\mvnw.cmd spring-boot:run
```

访问：

```text
http://localhost:8080/
```

前端单独开发：

```powershell
cd frontend
npm install
npm run dev
```

前端构建到 Spring Boot 静态目录：

```powershell
cd frontend
npm run build
cd ..
.\mvnw.cmd process-resources
```

## 说明

这是一个个人学习项目，重点是理解 LangChain4j 在 Spring Boot 项目中的基础使用方式，包括模型接入、流式响应、工具调用和记忆管理。
