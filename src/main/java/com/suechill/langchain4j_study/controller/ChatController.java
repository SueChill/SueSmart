package com.suechill.langchain4j_study.controller;

import com.suechill.langchain4j_study.constant.ChatConstants;
import com.suechill.langchain4j_study.service.ChatService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/ai") // 所有接口统一前缀，方便管理
public class ChatController {

    @Autowired
    private ChatService chatService;

    /**
     * GET 流式聊天接口。
     *
     * <p>conversationId 由 /ai/conversations 创建后返回，前端保存但不展示给用户编辑。</p>
     */
    @GetMapping(value = "/chat", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter chat(
            @RequestParam(value = "conversationId") String conversationId,
            @RequestParam(value = "message") String message) {
        return chatService.chat(conversationId, message);
    }
}
