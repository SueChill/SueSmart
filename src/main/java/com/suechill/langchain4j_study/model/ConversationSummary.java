package com.suechill.langchain4j_study.model;

import java.time.Instant;

/**
 * 会话列表展示用的摘要信息。
 */
public record ConversationSummary(
        String conversationId,
        String title,
        Instant createdAt,
        Instant updatedAt,
        String lastMessagePreview,
        long messageCount,
        boolean archived
) {
}
