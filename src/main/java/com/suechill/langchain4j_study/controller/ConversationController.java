package com.suechill.langchain4j_study.controller;

import com.suechill.langchain4j_study.model.ConversationSummary;
import com.suechill.langchain4j_study.model.StoredChatMessage;
import com.suechill.langchain4j_study.service.ConversationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 会话管理接口。
 */
@RestController
@RequestMapping("/ai/conversations")
public class ConversationController {

    private final ConversationService conversationService;

    public ConversationController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @PostMapping
    public ConversationSummary createConversation() {
        // 前端只拿返回的 conversationId 做请求参数，不再把它暴露成用户可编辑输入框。
        return conversationService.createConversation();
    }

    @GetMapping
    public List<ConversationSummary> listConversations() {
        return conversationService.listConversations();
    }

    @GetMapping("/{conversationId}/messages")
    public List<StoredChatMessage> listMessages(@PathVariable String conversationId) {
        return conversationService.listMessages(conversationId);
    }

    @PostMapping("/{conversationId}/archive")
    public void archiveConversation(@PathVariable String conversationId) {
        // 前端展示为“删除”，后端这里做软归档，避免直接物理删除会话数据。
        conversationService.archive(conversationId);
    }

    @PostMapping("/{conversationId}/clear")
    public void clearConversationMessages(@PathVariable String conversationId) {
        // 清空消息但保留会话壳，适合用户想重新开始当前会话的场景。
        conversationService.clearMessages(conversationId);
    }
}
