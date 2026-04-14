package com.suechill.langchain4j_study.config;

import com.suechill.langchain4j_study.assistant.ChatAssistant;
import com.suechill.langchain4j_study.memory.PersistentChatMemory;
import com.suechill.langchain4j_study.store.ChatMessageStore;
import com.suechill.langchain4j_study.tool.DateTimeTool;
import com.suechill.langchain4j_study.tool.WeatherTool;
import com.suechill.langchain4j_study.util.LogTextUtils;
import dev.langchain4j.memory.chat.ChatMemoryProvider;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.service.tool.BeforeToolExecution;
import dev.langchain4j.service.tool.ToolExecution;
import dev.langchain4j.service.AiServices;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * AI Services 配置。
 */
@Configuration
public class AiServiceConfig {

    private static final Logger log = LoggerFactory.getLogger(AiServiceConfig.class);

    @Value("${chat.log.max-length:1000}")
    private int logMaxLength;

    @Bean
    public ChatMemoryProvider chatMemoryProvider(ChatMessageStore chatMessageStore,
                                                 @Value("${chat.memory.max-messages:10}") int maxMessages,
                                                 @Value("${chat.log.max-length:1000}") int memoryLogMaxLength) {
        // memoryId 就是 @MemoryId 传进来的 conversationId。
        return memoryId -> new PersistentChatMemory(memoryId, maxMessages, memoryLogMaxLength, chatMessageStore);
    }

    @Bean
    public ChatAssistant chatAssistant(StreamingChatModel streamingChatModel,
                                       ChatMemoryProvider chatMemoryProvider,
                                       DateTimeTool dateTimeTool,
                                       WeatherTool weatherTool) {
        // 这里生成 ChatAssistant 的代理实现，并把模型、记忆、工具都挂到这个代理上。
        return AiServices.builder(ChatAssistant.class)
                .streamingChatModel(streamingChatModel)
                .chatMemoryProvider(chatMemoryProvider)
                .tools(dateTimeTool, weatherTool)
                .beforeToolExecution(this::logBeforeToolExecution)
                .afterToolExecution(this::logAfterToolExecution)
                .build();
    }

    private void logBeforeToolExecution(BeforeToolExecution beforeToolExecution) {
        // 记录模型决定调用哪个工具，以及模型给出的工具参数。
        log.info(
                "LLM调用工具 | tool={} | arguments={}",
                beforeToolExecution.request().name(),
                LogTextUtils.safe(beforeToolExecution.request().arguments(), logMaxLength)
        );
    }

    private void logAfterToolExecution(ToolExecution toolExecution) {
        // 记录工具执行结果，方便串起“模型 -> 工具 -> 模型最终回答”的链路。
        log.info(
                "工具返回数据 | tool={} | failed={} | result={}",
                toolExecution.request().name(),
                toolExecution.hasFailed(),
                LogTextUtils.safe(toolExecution.result(), logMaxLength)
        );
    }
}
