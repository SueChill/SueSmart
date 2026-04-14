package com.suechill.langchain4j_study.store;

import com.suechill.langchain4j_study.model.StoredChatMessage;
import dev.langchain4j.data.message.ChatMessage;

import java.util.List;

/**
 * 聊天消息存储抽象，后续换 MySQL、MongoDB 或文件存储时不用改 ChatMemory。
 */
public interface ChatMessageStore {

    /**
     * 追加一条 LangChain4j 消息。
     *
     * <p>AI Services 会在用户消息、模型消息、工具结果产生时调用 ChatMemory.add()，
     * 最终都会走到这里落库。</p>
     */
    void append(String conversationId, ChatMessage message);

    /**
     * 查询最近 N 条消息作为模型上下文。
     *
     * <p>这里返回 LangChain4j 的 ChatMessage，是为了让 ChatMemory 可以直接交给模型。</p>
     */
    List<ChatMessage> listRecentMessages(String conversationId, int limit);

    /**
     * 查询完整消息历史，主要给前端恢复聊天记录用。
     */
    List<StoredChatMessage> listAll(String conversationId);

    /**
     * 清空指定会话的消息历史。
     */
    void clear(String conversationId);
}
