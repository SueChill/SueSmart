package com.suechill.langchain4j_study.store.redis;

/**
 * Redis key 统一放这里，避免散落在各个存储类中。
 */
final class RedisKeys {

    // 活跃会话索引：score 是 updatedAt，value 是 conversationId。
    static final String CONVERSATION_INDEX = "chat:conversations";

    private RedisKeys() {
    }

    static String conversationMeta(String conversationId) {
        return "chat:conversation:" + conversationId + ":meta";
    }

    static String conversationMessages(String conversationId) {
        return "chat:conversation:" + conversationId + ":messages";
    }
}
