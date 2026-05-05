package com.zp.aicodinglangchain4j.workspace;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

@Service
public class AutomationService {

    private final JdbcTemplate jdbc;

    public AutomationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<AutomationTask> list() {
        return jdbc.query("""
                SELECT id, name, type, enabled, updated_at
                FROM automation_task
                ORDER BY updated_at DESC
                """, (rs, rowNum) -> new AutomationTask(
                rs.getString("id"),
                rs.getString("name"),
                rs.getString("type"),
                rs.getBoolean("enabled"),
                rs.getTimestamp("updated_at").toInstant()
        ));
    }

    public AutomationTask create(AutomationTaskRequest request) {
        String id = UUID.randomUUID().toString();
        String name = request == null || request.name() == null || request.name().isBlank() ? "未命名自动化" : request.name().trim();
        String type = request == null || request.type() == null || request.type().isBlank() ? "manual" : request.type().trim();
        boolean enabled = request == null || request.enabled();
        Instant now = Instant.now();
        jdbc.update("INSERT INTO automation_task (id, name, type, enabled, updated_at) VALUES (?, ?, ?, ?, ?)",
                id, name, type, enabled, java.sql.Timestamp.from(now));
        return new AutomationTask(id, name, type, enabled, now);
    }

    public AutomationTask toggle(String id, boolean enabled) {
        Instant now = Instant.now();
        int updated = jdbc.update("UPDATE automation_task SET enabled = ?, updated_at = ? WHERE id = ?", enabled, java.sql.Timestamp.from(now), id);
        if (updated == 0) {
            throw new NoSuchElementException("自动化任务不存在");
        }
        return get(id);
    }

    public void delete(String id) {
        int updated = jdbc.update("DELETE FROM automation_task WHERE id = ?", id);
        if (updated == 0) {
            throw new NoSuchElementException("自动化任务不存在");
        }
    }

    private AutomationTask get(String id) {
        return jdbc.query("SELECT id, name, type, enabled, updated_at FROM automation_task WHERE id = ?",
                rs -> {
                    if (!rs.next()) {
                        throw new NoSuchElementException("自动化任务不存在");
                    }
                    return new AutomationTask(
                            rs.getString("id"),
                            rs.getString("name"),
                            rs.getString("type"),
                            rs.getBoolean("enabled"),
                            rs.getTimestamp("updated_at").toInstant()
                    );
                }, id);
    }

    public record AutomationTaskRequest(String name, String type, boolean enabled) {
    }
}
