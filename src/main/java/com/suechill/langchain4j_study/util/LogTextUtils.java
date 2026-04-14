package com.suechill.langchain4j_study.util;

/**
 * 日志文本处理工具，避免大段消息或敏感字段直接刷屏。
 */
public final class LogTextUtils {

    private LogTextUtils() {
    }

    public static String safe(String text, int maxLength) {
        if (text == null) {
            return "";
        }
        String masked = maskSecret(text);
        if (maxLength <= 0 || masked.length() <= maxLength) {
            return masked;
        }
        return masked.substring(0, maxLength) + "...(已截断，原长度=" + masked.length() + ")";
    }

    private static String maskSecret(String text) {
        return text
                .replaceAll("sk-[A-Za-z0-9_-]{8,}", "sk-****")
                .replaceAll("(?i)(api[_-]?key\\s*[:=]\\s*)[^\\s,}]+", "$1****")
                .replaceAll("(?i)(authorization\\s*[:=]\\s*bearer\\s+)[^\\s,}]+", "$1****")
                .replaceAll("-----BEGIN [^-]+-----[\\s\\S]*?-----END [^-]+-----", "-----BEGIN PRIVATE KEY-----****-----END PRIVATE KEY-----");
    }
}
