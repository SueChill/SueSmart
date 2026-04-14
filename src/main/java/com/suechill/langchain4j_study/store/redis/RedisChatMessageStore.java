package com.suechill.langchain4j_study.store.redis;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.suechill.langchain4j_study.model.StoredChatMessage;
import com.suechill.langchain4j_study.model.ToolCallData;
import com.suechill.langchain4j_study.store.ChatMessageStore;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Redis 消息存储实现。
 *
 * <p>消息历史和模型记忆共用同一个数据源：完整消息进 Redis List，
 * ChatMemory 只从 List 尾部取最近 N 条作为上下文。</p>
 */
@Repository
public class RedisChatMessageStore implements ChatMessageStore {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public RedisChatMessageStore(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public void append(String conversationId, ChatMessage message) {
        // Redis List 只存 JSON，避免把 LangChain4j 对象直接绑死在存储结构里。
        StoredChatMessage storedMessage = toStoredMessage(conversationId, message);
        String json = toJson(storedMessage);
        redisTemplate.opsForList().rightPush(RedisKeys.conversationMessages(conversationId), json);
        touchConversation(conversationId, storedMessage);
    }

    @Override
    public List<ChatMessage> listRecentMessages(String conversationId, int limit) {
        // 从 List 尾部取最近 N 条，这部分就是模型真正能看到的“短期记忆”。
        List<String> jsonMessages = redisTemplate.opsForList()
                .range(RedisKeys.conversationMessages(conversationId), -limit, -1);
        if (jsonMessages == null || jsonMessages.isEmpty()) {
            return List.of();
        }
        return jsonMessages.stream()
                .map(this::fromJson)
                .map(this::toChatMessage)
                .toList();
    }

    @Override
    public List<StoredChatMessage> listAll(String conversationId) {
        // 前端历史消息需要完整列表，所以这里返回持久化结构，不再转成 LangChain4j 消息。
        List<String> jsonMessages = redisTemplate.opsForList()
                .range(RedisKeys.conversationMessages(conversationId), 0, -1);
        if (jsonMessages == null || jsonMessages.isEmpty()) {
            return List.of();
        }
        return jsonMessages.stream()
                .map(this::fromJson)
                .toList();
    }

    @Override
    public void clear(String conversationId) {
        redisTemplate.delete(RedisKeys.conversationMessages(conversationId));
    }

    private StoredChatMessage toStoredMessage(String conversationId, ChatMessage message) {
        // 这里做一次防腐转换：LangChain4j 的消息对象 -> 我们自己的存储 DTO。
        String role = message.type().name();
        String content = "";
        List<ToolCallData> toolCalls = List.of();
        String toolCallId = null;
        String toolName = null;
        Boolean error = null;

        if (message instanceof UserMessage userMessage) {
            content = userMessage.hasSingleText() ? userMessage.singleText() : userMessage.contents().toString();
        } else if (message instanceof AiMessage aiMessage) {
            content = aiMessage.text();
            if (aiMessage.hasToolExecutionRequests()) {
                // AIMessage 里可能只有工具调用请求，没有最终文本；工具参数也要存下来。
                toolCalls = aiMessage.toolExecutionRequests().stream()
                        .map(request -> new ToolCallData(request.id(), request.name(), request.arguments()))
                        .toList();
            }
        } else if (message instanceof ToolExecutionResultMessage toolResultMessage) {
            // 工具执行结果要保留 toolCallId，模型后续才能把结果和调用请求对应起来。
            content = toolResultMessage.text();
            toolCallId = toolResultMessage.id();
            toolName = toolResultMessage.toolName();
            error = toolResultMessage.isError();
        } else if (message instanceof SystemMessage systemMessage) {
            content = systemMessage.text();
        } else {
            content = message.toString();
        }

        return new StoredChatMessage(
                UUID.randomUUID().toString(),
                conversationId,
                role,
                content,
                toolCalls,
                toolCallId,
                toolName,
                error,
                Instant.now()
        );
    }

    private ChatMessage toChatMessage(StoredChatMessage storedMessage) {
        // 模型记忆读取时，需要把 Redis 里的 DTO 再还原成 LangChain4j 能识别的消息类型。
        String content = storedMessage.content() == null ? "" : storedMessage.content();
        return switch (storedMessage.role()) {
            case "USER" -> UserMessage.from(content);
            case "AI" -> toAiMessage(storedMessage, content);
            case "TOOL_EXECUTION_RESULT" -> ToolExecutionResultMessage.builder()
                    .id(storedMessage.toolCallId())
                    .toolName(storedMessage.toolName())
                    .text(content)
                    .isError(storedMessage.error())
                    .build();
            case "SYSTEM" -> SystemMessage.from(content);
            default -> SystemMessage.from(content);
        };
    }

    private AiMessage toAiMessage(StoredChatMessage storedMessage, String content) {
        // 还原 AIMessage 时必须把 toolCalls 一起带上，否则工具结果消息会失去上文。
        List<ToolExecutionRequest> requests = storedMessage.toolCalls() == null
                ? List.of()
                : storedMessage.toolCalls().stream()
                .map(toolCall -> ToolExecutionRequest.builder()
                        .id(toolCall.id())
                        .name(toolCall.name())
                        .arguments(toolCall.arguments())
                        .build())
                .toList();

        if (requests.isEmpty()) {
            return AiMessage.from(content);
        }
        return AiMessage.from(content, requests);
    }

    private String toJson(StoredChatMessage storedMessage) {
        try {
            return objectMapper.writeValueAsString(storedMessage);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("消息序列化失败", e);
        }
    }

    private StoredChatMessage fromJson(String json) {
        try {
            return objectMapper.readValue(json, StoredChatMessage.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("消息反序列化失败", e);
        }
    }

    private void touchConversation(String conversationId, StoredChatMessage storedMessage) {
        // 消息写入后顺便维护会话摘要，侧边栏列表就不需要扫描完整消息列表。
        String metaKey = RedisKeys.conversationMeta(conversationId);
        if (Boolean.FALSE.equals(redisTemplate.hasKey(metaKey))) {
            return;
        }

        long now = Instant.now().toEpochMilli();
        redisTemplate.opsForHash().put(metaKey, "updatedAt", String.valueOf(now));
        redisTemplate.opsForHash().increment(metaKey, "messageCount", 1);
        if (("USER".equals(storedMessage.role()) || "AI".equals(storedMessage.role()))
                && storedMessage.content() != null
                && !storedMessage.content().isBlank()) {
            redisTemplate.opsForHash().put(metaKey, "lastMessagePreview", preview(storedMessage.content()));
        }
        redisTemplate.opsForZSet().add(RedisKeys.CONVERSATION_INDEX, conversationId, now);
    }

    private String preview(String content) {
        String normalized = content.replaceAll("\\s+", " ").trim();
        if (normalized.length() <= 40) {
            return normalized;
        }
        return normalized.substring(0, 40);
    }
}
