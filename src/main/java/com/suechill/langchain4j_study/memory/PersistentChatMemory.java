package com.suechill.langchain4j_study.memory;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.suechill.langchain4j_study.store.ChatMessageStore;
import com.suechill.langchain4j_study.util.LogTextUtils;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.memory.ChatMemory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 持久化聊天记忆。
 *
 * <p>它只依赖 ChatMessageStore 抽象，不关心底层是 Redis 还是其他数据库。</p>
 */
public class PersistentChatMemory implements ChatMemory {

    private static final Logger log = LoggerFactory.getLogger(PersistentChatMemory.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();

    private final Object id;
    private final int maxMessages;
    private final int logMaxLength;
    private final ChatMessageStore chatMessageStore;

    public PersistentChatMemory(Object id, int maxMessages, int logMaxLength, ChatMessageStore chatMessageStore) {
        this.id = id;
        this.maxMessages = maxMessages;
        this.logMaxLength = logMaxLength;
        this.chatMessageStore = chatMessageStore;
    }

    @Override
    public Object id() {
        return id;
    }

    @Override
    public void add(ChatMessage message) {
        // AI Services 写入用户消息、工具调用、工具结果、模型回复时都会走这里。
        chatMessageStore.append(id.toString(), message);
    }

    @Override
    public List<ChatMessage> messages() {
        // 只取最近 maxMessages 条作为上下文，避免把完整历史全部塞给模型。
        List<ChatMessage> messages = chatMessageStore.listRecentMessages(id.toString(), maxMessages);
        log.info("调用记忆消息 | conversationId={} | messages={}", id, LogTextUtils.safe(toJson(messages), logMaxLength));
        return messages;
    }

    @Override
    public void clear() {
        chatMessageStore.clear(id.toString());
    }

    private String toJson(List<ChatMessage> messages) {
        try {
            return objectMapper.writeValueAsString(messages.stream()
                    .map(this::toLogMessage)
                    .toList());
        } catch (JsonProcessingException e) {
            return messages.toString();
        }
    }

    private Map<String, Object> toLogMessage(ChatMessage message) {
        Map<String, Object> logMessage = new LinkedHashMap<>();
        logMessage.put("role", message.type().name());

        if (message instanceof UserMessage userMessage) {
            logMessage.put("content", userMessage.hasSingleText() ? userMessage.singleText() : userMessage.contents().toString());
            return logMessage;
        }

        if (message instanceof AiMessage aiMessage) {
            logMessage.put("content", aiMessage.text());
            if (aiMessage.hasToolExecutionRequests()) {
                logMessage.put("toolCalls", aiMessage.toolExecutionRequests().stream()
                        .map(this::toLogToolCall)
                        .toList());
            }
            return logMessage;
        }

        if (message instanceof ToolExecutionResultMessage toolResultMessage) {
            logMessage.put("toolName", toolResultMessage.toolName());
            logMessage.put("content", toolResultMessage.text());
            logMessage.put("isError", toolResultMessage.isError());
            return logMessage;
        }

        if (message instanceof SystemMessage systemMessage) {
            logMessage.put("content", systemMessage.text());
            return logMessage;
        }

        logMessage.put("content", message.toString());
        return logMessage;
    }

    private Map<String, Object> toLogToolCall(ToolExecutionRequest request) {
        Map<String, Object> toolCall = new LinkedHashMap<>();
        toolCall.put("id", request.id());
        toolCall.put("name", request.name());
        toolCall.put("arguments", request.arguments());
        return toolCall;
    }
}
