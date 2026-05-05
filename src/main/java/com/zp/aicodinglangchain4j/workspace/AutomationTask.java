package com.zp.aicodinglangchain4j.workspace;

import java.time.Instant;

public record AutomationTask(String id, String name, String type, boolean enabled, Instant updatedAt) {
}
