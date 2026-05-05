package com.zp.aicodinglangchain4j.chat;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class MysqlChatMemoryStore implements ChatMemoryStore {

    private final JdbcTemplate jdbc;

    public MysqlChatMemoryStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ChatMessage> getMessages(Object memoryId) {
        String conversationId = String.valueOf(memoryId);
        List<String> rows = jdbc.queryForList(
                "SELECT content FROM chat_memory WHERE conversation_id = ? ORDER BY id",
                String.class, conversationId);
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        try {
            // New format: single row containing a complete JSON array
            if (rows.size() == 1) {
                return ChatMessageDeserializer.messagesFromJson(rows.get(0));
            }
            // Legacy format: multiple rows, each containing one JSON object — join into array
            StringBuilder jsonBuilder = new StringBuilder("[");
            for (int i = 0; i < rows.size(); i++) {
                if (i > 0) {
                    jsonBuilder.append(",");
                }
                jsonBuilder.append(rows.get(i));
            }
            jsonBuilder.append("]");
            return ChatMessageDeserializer.messagesFromJson(jsonBuilder.toString());
        } catch (Exception e) {
            // Corrupted legacy data (e.g. GROUP_CONCAT truncation) — clear and start fresh
            jdbc.update("DELETE FROM chat_memory WHERE conversation_id = ?", conversationId);
            return List.of();
        }
    }

    @Override
    public void updateMessages(Object memoryId, List<ChatMessage> messages) {
        String conversationId = String.valueOf(memoryId);
        String json = ChatMessageSerializer.messagesToJson(messages);
        jdbc.update("DELETE FROM chat_memory WHERE conversation_id = ?", conversationId);
        jdbc.update("INSERT INTO chat_memory (conversation_id, type, content) VALUES (?, ?, ?)",
                conversationId, "ALL", json);
    }

    @Override
    public void deleteMessages(Object memoryId) {
        String conversationId = String.valueOf(memoryId);
        jdbc.update("DELETE FROM chat_memory WHERE conversation_id = ?", conversationId);
    }
}
