package com.suechill.langchain4j_study.memory;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.memory.ChatMemory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 简单的窗口聊天记忆，只保留最近 maxMessages 条消息。
 *
 * <p>这里实现 LangChain4j 的 ChatMemory 接口，方便先理解 ChatMemory 的工作方式：
 * 每次调用模型前取出 messages()，每次模型回复后再 add() 回记忆。</p>
 */
public class SimpleWindowChatMemory implements ChatMemory {

    private static final Logger log = LoggerFactory.getLogger(SimpleWindowChatMemory.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();

    private final Object id;
    private final int maxMessages;
    private final List<ChatMessage> messages = new ArrayList<>();

    public SimpleWindowChatMemory(Object id, int maxMessages) {
        this.id = id;
        this.maxMessages = maxMessages;
    }

    @Override
    public Object id() {
        return id;
    }

    @Override
    public synchronized void add(ChatMessage message) {
        messages.add(message);
        removeOldMessages();
    }

    @Override
    public synchronized List<ChatMessage> messages() {
        List<ChatMessage> snapshot = List.copyOf(messages);
        // AI Services 调模型前会取这里的 messages，所以这里最适合观察实际上下文。
        log.info("发送给模型的消息 | memoryId={} | messages={}", id, toJson(snapshot));
        return snapshot;
    }

    @Override
    public synchronized void clear() {
        messages.clear();
    }

    private void removeOldMessages() {
        while (messages.size() > maxMessages) {
            messages.remove(0);
        }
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
        // 不直接打印 message.toString()，而是整理成更接近模型消息结构的 JSON。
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
