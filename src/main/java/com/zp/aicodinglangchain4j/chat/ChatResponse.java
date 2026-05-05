package com.zp.aicodinglangchain4j.chat;

import com.zp.aicodinglangchain4j.rag.RetrievedSource;

import java.util.List;

public record ChatResponse(String answer, List<RetrievedSource> sources) {
}
