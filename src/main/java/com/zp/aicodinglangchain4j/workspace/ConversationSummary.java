package com.zp.aicodinglangchain4j.workspace;

import java.time.Instant;

public record ConversationSummary(String conversationId, String title, int messageCount, Instant updatedAt) {
}
