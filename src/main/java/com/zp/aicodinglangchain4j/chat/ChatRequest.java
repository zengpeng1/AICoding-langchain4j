package com.zp.aicodinglangchain4j.chat;

public record ChatRequest(
        String message,
        String conversationId,
        String modelId,
        String ragMode,
        String promptTemplateId,
        Integer retrievalLimit
) {

    public ChatRequest(String message, String conversationId) {
        this(message, conversationId, "glm-4-flash", "auto", null, null);
    }
}
