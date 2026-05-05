package com.zp.aicodinglangchain4j.workspace;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

@Service
public class ConversationService {

    private final JdbcTemplate jdbc;

    public ConversationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<ConversationSummary> list() {
        return jdbc.query("""
                SELECT conversation_id, content, created_at
                FROM chat_memory
                ORDER BY created_at DESC
                """, (rs, rowNum) -> toSummary(
                rs.getString("conversation_id"),
                rs.getString("content"),
                rs.getTimestamp("created_at")
        ));
    }

    public void delete(String conversationId) {
        jdbc.update("DELETE FROM chat_memory WHERE conversation_id = ?", conversationId);
    }

    private ConversationSummary toSummary(String conversationId, String content, Timestamp updatedAt) {
        List<ChatMessage> messages = deserialize(content);
        String title = "新对话";
        if (!messages.isEmpty()) {
            title = messages.getFirst().toString();
        }
        return new ConversationSummary(
                conversationId,
                title.length() > 40 ? title.substring(0, 40) : title,
                messages.size(),
                updatedAt == null ? Instant.EPOCH : updatedAt.toInstant()
        );
    }

    private List<ChatMessage> deserialize(String content) {
        try {
            return ChatMessageDeserializer.messagesFromJson(content);
        } catch (Exception ex) {
            return List.of();
        }
    }
}
