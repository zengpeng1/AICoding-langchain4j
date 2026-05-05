package com.zp.aicodinglangchain4j.workspace;

import java.time.Instant;

public record WorkspaceStatus(
        int documentCount,
        int conversationCount,
        String modelId,
        String ragMode,
        Instant lastDocumentAt,
        String status
) {
}
