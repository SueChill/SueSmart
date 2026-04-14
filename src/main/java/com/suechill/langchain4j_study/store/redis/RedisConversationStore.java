package com.suechill.langchain4j_study.store.redis;

import com.suechill.langchain4j_study.model.ConversationSummary;
import com.suechill.langchain4j_study.store.ConversationStore;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Redis 会话元数据实现。
 */
@Repository
public class RedisConversationStore implements ConversationStore {

    private final StringRedisTemplate redisTemplate;

    public RedisConversationStore(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public ConversationSummary create(String title) {
        // conversationId 由后端生成，前端只保存并使用，不展示给用户编辑。
        String conversationId = UUID.randomUUID().toString();
        long now = Instant.now().toEpochMilli();
        Map<String, String> meta = new LinkedHashMap<>();
        meta.put("conversationId", conversationId);
        meta.put("title", title);
        meta.put("createdAt", String.valueOf(now));
        meta.put("updatedAt", String.valueOf(now));
        meta.put("lastMessagePreview", "");
        meta.put("messageCount", "0");
        meta.put("archived", "false");

        redisTemplate.opsForHash().putAll(RedisKeys.conversationMeta(conversationId), meta);
        // ZSet 用 updatedAt 排序，拿会话列表时可以快速按最近使用时间倒序取。
        redisTemplate.opsForZSet().add(RedisKeys.CONVERSATION_INDEX, conversationId, now);
        return toSummary(meta);
    }

    @Override
    public Optional<ConversationSummary> find(String conversationId) {
        Map<Object, Object> meta = redisTemplate.opsForHash().entries(RedisKeys.conversationMeta(conversationId));
        if (meta.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(toSummary(meta));
    }

    @Override
    public List<ConversationSummary> listActive() {
        // 学习版一次取最近 50 个会话，后续用户量上来再做分页游标。
        var ids = redisTemplate.opsForZSet().reverseRange(RedisKeys.CONVERSATION_INDEX, 0, 50);
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return ids.stream()
                .map(this::find)
                .flatMap(Optional::stream)
                .filter(summary -> !summary.archived())
                .sorted(Comparator.comparing(ConversationSummary::updatedAt).reversed())
                .toList();
    }

    @Override
    public boolean exists(String conversationId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(RedisKeys.conversationMeta(conversationId)));
    }

    @Override
    public void updateTitle(String conversationId, String title) {
        redisTemplate.opsForHash().put(RedisKeys.conversationMeta(conversationId), "title", title);
    }

    @Override
    public void touch(String conversationId) {
        long now = Instant.now().toEpochMilli();
        redisTemplate.opsForHash().put(RedisKeys.conversationMeta(conversationId), "updatedAt", String.valueOf(now));
        redisTemplate.opsForZSet().add(RedisKeys.CONVERSATION_INDEX, conversationId, now);
    }

    @Override
    public void archive(String conversationId) {
        // 归档时保留 meta 和 messages，只从活跃列表中移除。
        redisTemplate.opsForHash().put(RedisKeys.conversationMeta(conversationId), "archived", "true");
        redisTemplate.opsForZSet().remove(RedisKeys.CONVERSATION_INDEX, conversationId);
    }

    @Override
    public void clearMessages(String conversationId) {
        // 清空消息后重置摘要字段，但会话仍然保留在列表里。
        long now = Instant.now().toEpochMilli();
        String metaKey = RedisKeys.conversationMeta(conversationId);
        redisTemplate.delete(RedisKeys.conversationMessages(conversationId));
        redisTemplate.opsForHash().put(metaKey, "updatedAt", String.valueOf(now));
        redisTemplate.opsForHash().put(metaKey, "lastMessagePreview", "");
        redisTemplate.opsForHash().put(metaKey, "messageCount", "0");
        redisTemplate.opsForZSet().add(RedisKeys.CONVERSATION_INDEX, conversationId, now);
    }

    private ConversationSummary toSummary(Map<?, ?> meta) {
        return new ConversationSummary(
                value(meta, "conversationId"),
                value(meta, "title"),
                instant(meta, "createdAt"),
                instant(meta, "updatedAt"),
                value(meta, "lastMessagePreview"),
                longValue(meta, "messageCount"),
                Boolean.parseBoolean(value(meta, "archived"))
        );
    }

    private String value(Map<?, ?> meta, String key) {
        Object value = meta.get(key);
        return value == null ? "" : value.toString();
    }

    private Instant instant(Map<?, ?> meta, String key) {
        String value = value(meta, key);
        if (value.isBlank()) {
            return Instant.EPOCH;
        }
        return Instant.ofEpochMilli(Long.parseLong(value));
    }

    private long longValue(Map<?, ?> meta, String key) {
        String value = value(meta, key);
        if (value.isBlank()) {
            return 0L;
        }
        return Long.parseLong(value);
    }
}
