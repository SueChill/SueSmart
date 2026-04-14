package com.suechill.langchain4j_study.model;

import java.time.Instant;
import java.util.List;

/**
 * 存到 Redis 的消息结构，不直接暴露 LangChain4j 内部对象。
 */
public record StoredChatMessage(
        String messageId,
        String conversationId,
        String role,
        String content,
        List<ToolCallData> toolCalls,
        String toolCallId,
        String toolName,
        Boolean error,
        Instant createdAt
) {
}
