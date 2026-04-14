package com.suechill.langchain4j_study.store;

import com.suechill.langchain4j_study.model.ConversationSummary;

import java.util.List;
import java.util.Optional;

/**
 * 会话元数据存储抽象，会话列表、标题、归档状态都走这里。
 */
public interface ConversationStore {

    /**
     * 创建会话元数据，只生成会话壳子，不写入任何聊天消息。
     */
    ConversationSummary create(String title);

    /**
     * 查询单个会话元数据。
     */
    Optional<ConversationSummary> find(String conversationId);

    /**
     * 查询未归档会话列表，按最近更新时间倒序展示。
     */
    List<ConversationSummary> listActive();

    /**
     * 判断会话是否存在，用于聊天前校验 conversationId 不是随便伪造的。
     */
    boolean exists(String conversationId);

    /**
     * 更新标题。当前策略是第一条用户消息截断生成标题。
     */
    void updateTitle(String conversationId, String title);

    /**
     * 刷新会话活跃时间，让会话列表排序往前移动。
     */
    void touch(String conversationId);

    /**
     * 软删除会话。这里不用 DELETE 物理删，后面要恢复或审计会更稳。
     */
    void archive(String conversationId);

    /**
     * 清空会话消息，同时保留会话本身。
     */
    void clearMessages(String conversationId);
}
