package com.zp.aicodinglangchain4j.workspace;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ConversationService {

    private final JdbcTemplate jdbc;

    public ConversationService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<ConversationSummary> list() {
        List<MessageRow> rows = jdbc.query("""
                SELECT conversation_id, type, content, created_at
                FROM chat_memory
                ORDER BY conversation_id, id
                """, (rs, rowNum) -> new MessageRow(
                rs.getString("conversation_id"),
                rs.getString("type"),
                rs.getString("content"),
                rs.getTimestamp("created_at")
        ));
        Map<String, ConversationAccumulator> conversations = new LinkedHashMap<>();
        for (MessageRow row : rows) {
            ConversationAccumulator accumulator = conversations.computeIfAbsent(row.conversationId(), ConversationAccumulator::new);
            accumulator.accept(row);
        }
        return conversations.values().stream()
                .map(ConversationAccumulator::toSummary)
                .sorted((left, right) -> right.updatedAt().compareTo(left.updatedAt()))
                .toList();
    }

    public void delete(String conversationId) {
        jdbc.update("DELETE FROM chat_memory WHERE conversation_id = ?", conversationId);
    }

    public List<ConversationMessage> messages(String conversationId) {
        List<MessageRow> rows = jdbc.query("""
                SELECT conversation_id, type, content, created_at
                FROM chat_memory
                WHERE conversation_id = ?
                ORDER BY id
                """, (rs, rowNum) -> new MessageRow(
                rs.getString("conversation_id"),
                rs.getString("type"),
                rs.getString("content"),
                rs.getTimestamp("created_at")
        ), conversationId);
        List<ChatMessage> messages = new ArrayList<>();
        for (MessageRow row : rows) {
            if ("ALL".equalsIgnoreCase(row.type())) {
                messages.addAll(deserializeMessages(row.content()));
                continue;
            }
            ChatMessage message = deserializeMessage(row.content());
            if (message != null) {
                messages.add(message);
            }
        }
        return messages.stream()
                .map(this::toConversationMessage)
                .filter(message -> message.content() != null && !message.content().isBlank())
                .toList();
    }

    private List<ChatMessage> deserializeMessages(String content) {
        try {
            return ChatMessageDeserializer.messagesFromJson(content);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private ChatMessage deserializeMessage(String content) {
        try {
            return ChatMessageDeserializer.messageFromJson(content);
        } catch (Exception ex) {
            return null;
        }
    }

    private ConversationMessage toConversationMessage(ChatMessage message) {
        if (message instanceof UserMessage userMessage) {
            return new ConversationMessage("user", userMessage.singleText());
        }
        if (message instanceof AiMessage aiMessage) {
            return new ConversationMessage("assistant", aiMessage.text());
        }
        return new ConversationMessage("assistant", message.toString());
    }

    private record MessageRow(String conversationId, String type, String content, Timestamp createdAt) {
    }

    private class ConversationAccumulator {
        private final String conversationId;
        private final List<ChatMessage> messages = new ArrayList<>();
        private Instant updatedAt = Instant.EPOCH;

        ConversationAccumulator(String conversationId) {
            this.conversationId = conversationId;
        }

        void accept(MessageRow row) {
            if (row.createdAt() != null) {
                Instant rowTime = row.createdAt().toInstant();
                if (rowTime.isAfter(updatedAt)) {
                    updatedAt = rowTime;
                }
            }
            if ("ALL".equalsIgnoreCase(row.type())) {
                messages.addAll(deserializeMessages(row.content()));
                return;
            }
            ChatMessage message = deserializeMessage(row.content());
            if (message != null) {
                messages.add(message);
            }
        }

        ConversationSummary toSummary() {
            String title = messages.stream()
                    .filter(UserMessage.class::isInstance)
                    .map(UserMessage.class::cast)
                    .map(UserMessage::singleText)
                    .filter(text -> text != null && !text.isBlank())
                    .findFirst()
                    .orElse("新对话");
            return new ConversationSummary(
                    conversationId,
                    title.length() > 40 ? title.substring(0, 40) : title,
                    messages.size(),
                    updatedAt
            );
        }
    }
}
