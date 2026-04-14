package com.suechill.langchain4j_study.model;

/**
 * 持久化工具调用信息，方便从 Redis 还原 LangChain4j 的工具调用消息。
 */
public record ToolCallData(
        String id,
        String name,
        String arguments
) {
}
