package com.suechill.langchain4j_study.service;

import com.suechill.langchain4j_study.assistant.ChatAssistant;
import com.suechill.langchain4j_study.constant.ChatConstants;
import com.suechill.langchain4j_study.util.LogTextUtils;
import dev.langchain4j.service.TokenStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;

/**
 * 封装 LangChain4j 的聊天模型调用，Controller 不直接依赖模型细节。
 */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    @Autowired
    private ChatAssistant chatAssistant;

    @Autowired
    private ConversationService conversationService;

    @Value("${chat.input.max-length:4000}")
    private int maxInputLength;

    @Value("${chat.log.max-length:1000}")
    private int logMaxLength;

    /*
    // 原来这里直接注入 StreamingChatModel，手动维护 ChatMemory，再把 memory.messages() 发给模型。
    // 现在改成 AI Services 后，这部分由 ChatAssistant 代理和 ChatMemoryProvider 接管。
    @Autowired
    private StreamingChatModel streamingChatModel;

    private final Map<String, ChatMemory> memories = new ConcurrentHashMap<>();
    */

    /**
     * 调用大模型进行带记忆的流式聊天。
     *
     * @param conversationId 会话 ID，同一个 ID 会复用同一段上下文
     * @param message 用户本轮输入
     */
    public SseEmitter chat(String conversationId, String message) {
        SseEmitter emitter = new SseEmitter(0L);
        if (message == null || message.isBlank()) {
            sendAndComplete(emitter, "chat-error", ChatConstants.EMPTY_MESSAGE_TIP);
            return emitter;
        }
        if (conversationId == null || conversationId.isBlank()) {
            sendAndComplete(emitter, "chat-error", ChatConstants.EMPTY_CONVERSATION_ID_TIP);
            return emitter;
        }

        String normalizedMessage = message.trim();
        if (normalizedMessage.length() > maxInputLength) {
            sendAndComplete(emitter, "chat-error", ChatConstants.MESSAGE_TOO_LONG_TIP);
            return emitter;
        }

        String normalizedConversationId = conversationId.trim();
        if (!conversationService.exists(normalizedConversationId)) {
            sendAndComplete(emitter, "chat-error", ChatConstants.CONVERSATION_NOT_FOUND_TIP);
            return emitter;
        }
        if (conversationService.archived(normalizedConversationId)) {
            sendAndComplete(emitter, "chat-error", ChatConstants.CONVERSATION_ARCHIVED_TIP);
            return emitter;
        }

        conversationService.prepareForUserMessage(normalizedConversationId, normalizedMessage);
        log.info("用户问题 | conversationId={} | message={}",
                normalizedConversationId,
                LogTextUtils.safe(normalizedMessage, logMaxLength));

        try {
            TokenStream tokenStream = chatAssistant.chat(normalizedConversationId, normalizedMessage);
            StringBuilder answer = new StringBuilder();
            tokenStream
                    .onPartialResponse(partialResponse -> {
                        answer.append(partialResponse);
                        send(emitter, "token", partialResponse);
                    })
                    .onCompleteResponse(response -> {
                        // AI Services 会把用户消息和模型完整回答写入 ChatMemoryProvider 提供的记忆。
                        log.info("模型回答 | conversationId={} | answer={}",
                                normalizedConversationId,
                                LogTextUtils.safe(answer.toString(), logMaxLength));
                        // done 事件也带上完整回答，前端如果漏掉 token 事件，还能用完整答案兜底展示。
                        sendAndComplete(emitter, "done", answer.toString());
                    })
                    .onError(error -> sendAndComplete(
                            emitter,
                            "chat-error",
                            ChatConstants.MODEL_CALL_FAILED_TIP + error.getMessage()
                    ))
                    .start();
        } catch (RuntimeException e) {
            sendAndComplete(emitter, "chat-error", ChatConstants.MODEL_CALL_FAILED_TIP + e.getMessage());
        }

        return emitter;

        /*
        // 原手写流式调用版本：自己取/建 ChatMemory，自己 add 用户消息和模型回答。
        ChatMemory memory = memories.computeIfAbsent(
                normalizedConversationId,
                id -> new SimpleWindowChatMemory(id, 10)
        );

        synchronized (memory) {
            // 先把用户消息放进记忆，再把整段记忆发给模型。
            memory.add(UserMessage.from(message));
            log.info("用户问题 | conversationId={} | message={}", normalizedConversationId, message);
        }

        streamingChatModel.chat(memory.messages(), new StreamingChatResponseHandler() {

            @Override
            public void onPartialResponse(String partialResponse) {
                send(emitter, "token", partialResponse);
            }

            @Override
            public void onCompleteResponse(ChatResponse response) {
                AiMessage aiMessage = response.aiMessage();
                synchronized (memory) {
                    // 模型完整回答结束后再写入记忆，避免把 token 碎片写进上下文。
                    memory.add(aiMessage);
                }
                log.info("模型回答 | conversationId={} | answer={}", normalizedConversationId, aiMessage.text());
                sendAndComplete(emitter, "done", "");
            }

            @Override
            public void onError(Throwable error) {
                sendAndComplete(
                        emitter,
                        "chat-error",
                        ChatConstants.MODEL_CALL_FAILED_TIP + error.getMessage()
                );
            }
        });

        return emitter;
        */
    }

    private void send(SseEmitter emitter, String eventName, String data) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
        } catch (IOException e) {
            emitter.completeWithError(e);
        }
    }

    private void sendAndComplete(SseEmitter emitter, String eventName, String data) {
        send(emitter, eventName, data);
        emitter.complete();
    }
}
