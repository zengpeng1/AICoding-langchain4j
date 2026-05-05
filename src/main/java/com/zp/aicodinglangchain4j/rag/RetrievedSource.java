package com.zp.aicodinglangchain4j.rag;

public record RetrievedSource(String documentId, String title, String excerpt, double score) {
}
