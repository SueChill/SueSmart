package com.suechill.langchain4j_study.constant;

/**
 * 聊天模块常量。
 */
public final class ChatConstants {

    public static final String EMPTY_CONVERSATION_ID_TIP = "缺少会话 ID";
    public static final String EMPTY_MESSAGE_TIP = "请输入消息内容";
    public static final String MODEL_CALL_FAILED_TIP = "模型调用失败，错误信息：";
    public static final String CONVERSATION_NOT_FOUND_TIP = "会话不存在，请先创建会话";
    public static final String CONVERSATION_ARCHIVED_TIP = "会话已归档，请新建或切换会话";
    public static final String MESSAGE_TOO_LONG_TIP = "消息太长，请缩短后再发送";

    private ChatConstants() {
    }
}
