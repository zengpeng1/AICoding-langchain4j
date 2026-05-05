package com.zp.aicodinglangchain4j.rag;

import java.time.Instant;

public record KnowledgeDocument(String id, String title, String content, Instant createdAt) {
}
