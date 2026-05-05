package com.zp.aicodinglangchain4j.workspace;

public record WorkspaceSettings(
        String modelId,
        String ragMode,
        int retrievalLimit,
        double temperature,
        boolean streamingEnabled
) {
}
