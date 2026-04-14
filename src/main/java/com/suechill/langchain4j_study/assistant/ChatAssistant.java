package com.suechill.langchain4j_study.assistant;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.TokenStream;
import dev.langchain4j.service.UserMessage;

/**
 * LangChain4j AI Services 接口。
 *
 * 框架会根据这个接口生成代理对象，把普通方法调用转换成大模型调用。
 */
public interface ChatAssistant {

    /**
     * @param conversationId 会话 ID，AI Services 会用它找到对应的记忆
     * @param message 用户本轮输入
     */
    TokenStream chat(@MemoryId String conversationId, @UserMessage String message);
}
