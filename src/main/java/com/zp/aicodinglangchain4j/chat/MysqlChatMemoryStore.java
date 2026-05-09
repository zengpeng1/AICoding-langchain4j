package com.zp.aicodinglangchain4j.chat;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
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
        List<MessageRow> rows = jdbc.query(
                "SELECT type, content FROM chat_memory WHERE conversation_id = ? ORDER BY id",
                (rs, rowNum) -> new MessageRow(rs.getString("type"), rs.getString("content")),
                conversationId);
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        try {
            if (rows.size() == 1 && "ALL".equalsIgnoreCase(rows.get(0).type())) {
                return ChatMessageDeserializer.messagesFromJson(rows.get(0).content());
            }
            StringBuilder jsonBuilder = new StringBuilder("[");
            for (int i = 0; i < rows.size(); i++) {
                if (i > 0) {
                    jsonBuilder.append(",");
                }
                jsonBuilder.append(rows.get(i).content());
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
        jdbc.update("DELETE FROM chat_memory WHERE conversation_id = ?", conversationId);
        List<Object[]> rows = new ArrayList<>();
        for (ChatMessage message : messages) {
            rows.add(new Object[]{
                    conversationId,
                    message.type().name(),
                    ChatMessageSerializer.messageToJson(message)
            });
        }
        if (!rows.isEmpty()) {
            jdbc.batchUpdate("INSERT INTO chat_memory (conversation_id, type, content) VALUES (?, ?, ?)", rows);
        }
    }

    @Override
    public void deleteMessages(Object memoryId) {
        String conversationId = String.valueOf(memoryId);
        jdbc.update("DELETE FROM chat_memory WHERE conversation_id = ?", conversationId);
    }

    private record MessageRow(String type, String content) {
    }
}
