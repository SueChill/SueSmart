package com.suechill.langchain4j_study.service;

import com.suechill.langchain4j_study.model.ConversationSummary;
import com.suechill.langchain4j_study.model.StoredChatMessage;
import com.suechill.langchain4j_study.store.ChatMessageStore;
import com.suechill.langchain4j_study.store.ConversationStore;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 会话业务层，Controller 不直接操作 Redis。
 */
@Service
public class ConversationService {

    private static final String DEFAULT_TITLE = "新会话";
    private static final int TITLE_MAX_LENGTH = 18;

    private final ConversationStore conversationStore;
    private final ChatMessageStore chatMessageStore;

    public ConversationService(ConversationStore conversationStore, ChatMessageStore chatMessageStore) {
        this.conversationStore = conversationStore;
        this.chatMessageStore = chatMessageStore;
    }

    public ConversationSummary createConversation() {
        return conversationStore.create(DEFAULT_TITLE);
    }

    public List<ConversationSummary> listConversations() {
        return conversationStore.listActive();
    }

    public List<StoredChatMessage> listMessages(String conversationId) {
        return chatMessageStore.listAll(conversationId);
    }

    public boolean exists(String conversationId) {
        return conversationStore.exists(conversationId);
    }

    public boolean archived(String conversationId) {
        return conversationStore.find(conversationId)
                .map(ConversationSummary::archived)
                .orElse(false);
    }

    public void archive(String conversationId) {
        conversationStore.archive(conversationId);
    }

    public void clearMessages(String conversationId) {
        chatMessageStore.clear(conversationId);
        conversationStore.clearMessages(conversationId);
    }

    public void prepareForUserMessage(String conversationId, String userMessage) {
        // 每次发送用户消息前先刷新会话活跃时间，侧边栏会按这个时间排序。
        conversationStore.touch(conversationId);
        conversationStore.find(conversationId)
                // 学习版先用第一条用户消息生成标题，避免每轮都调用模型总结标题。
                .filter(summary -> DEFAULT_TITLE.equals(summary.title()))
                .ifPresent(summary -> conversationStore.updateTitle(conversationId, titleFrom(userMessage)));
    }

    private String titleFrom(String message) {
        // 标题只用于侧边栏展示，截断即可；真正完整消息仍然存在消息列表里。
        String title = message.replaceAll("\\s+", " ").trim();
        if (title.length() <= TITLE_MAX_LENGTH) {
            return title;
        }
        return title.substring(0, TITLE_MAX_LENGTH);
    }
}
