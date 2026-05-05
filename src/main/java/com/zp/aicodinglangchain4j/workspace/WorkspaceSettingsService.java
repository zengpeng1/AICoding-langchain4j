package com.zp.aicodinglangchain4j.workspace;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Instant;

@Service
public class WorkspaceSettingsService {

    private static final WorkspaceSettings DEFAULTS = new WorkspaceSettings("glm-4-flash", "auto", 4, 1.0, true);

    private final JdbcTemplate jdbc;

    public WorkspaceSettingsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public WorkspaceSettings get() {
        return new WorkspaceSettings(
                getValue("modelId", DEFAULTS.modelId()),
                getValue("ragMode", DEFAULTS.ragMode()),
                parseInt(getValue("retrievalLimit", String.valueOf(DEFAULTS.retrievalLimit())), DEFAULTS.retrievalLimit()),
                parseDouble(getValue("temperature", String.valueOf(DEFAULTS.temperature())), DEFAULTS.temperature()),
                Boolean.parseBoolean(getValue("streamingEnabled", String.valueOf(DEFAULTS.streamingEnabled())))
        );
    }

    public WorkspaceSettings update(WorkspaceSettings settings) {
        WorkspaceSettings sanitized = sanitize(settings);
        putValue("modelId", sanitized.modelId());
        putValue("ragMode", sanitized.ragMode());
        putValue("retrievalLimit", String.valueOf(sanitized.retrievalLimit()));
        putValue("temperature", String.valueOf(sanitized.temperature()));
        putValue("streamingEnabled", String.valueOf(sanitized.streamingEnabled()));
        return sanitized;
    }

    public WorkspaceStatus status() {
        WorkspaceSettings settings = get();
        Integer documentCount = jdbc.queryForObject("SELECT COUNT(*) FROM knowledge_document", Integer.class);
        Integer conversationCount = jdbc.queryForObject("SELECT COUNT(DISTINCT conversation_id) FROM chat_memory", Integer.class);
        Timestamp lastDocumentAt = jdbc.queryForObject("SELECT MAX(created_at) FROM knowledge_document", Timestamp.class);
        return new WorkspaceStatus(
                documentCount == null ? 0 : documentCount,
                conversationCount == null ? 0 : conversationCount,
                settings.modelId(),
                settings.ragMode(),
                lastDocumentAt == null ? null : lastDocumentAt.toInstant(),
                "ready"
        );
    }

    private WorkspaceSettings sanitize(WorkspaceSettings settings) {
        if (settings == null) {
            return DEFAULTS;
        }
        String modelId = blankToDefault(settings.modelId(), DEFAULTS.modelId());
        String ragMode = normalizeRagMode(settings.ragMode());
        int retrievalLimit = Math.max(1, Math.min(12, settings.retrievalLimit()));
        double temperature = Math.max(0.0, Math.min(2.0, settings.temperature()));
        return new WorkspaceSettings(modelId, ragMode, retrievalLimit, temperature, settings.streamingEnabled());
    }

    private String getValue(String key, String fallback) {
        String value = jdbc.query("SELECT setting_value FROM workspace_setting WHERE setting_key = ?",
                rs -> rs.next() ? rs.getString("setting_value") : null,
                key);
        return value == null || value.isBlank() ? fallback : value;
    }

    private void putValue(String key, String value) {
        jdbc.update("""
                INSERT INTO workspace_setting (setting_key, setting_value, updated_at)
                VALUES (?, ?, ?)
                ON DUPLICATE KEY UPDATE setting_value = VALUES(setting_value), updated_at = VALUES(updated_at)
                """, key, value, Timestamp.from(Instant.now()));
    }

    private static String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private static String normalizeRagMode(String value) {
        String clean = blankToDefault(value, DEFAULTS.ragMode()).toLowerCase();
        return ("chat".equals(clean) || "forced".equals(clean)) ? clean : "auto";
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static double parseDouble(String value, double fallback) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
