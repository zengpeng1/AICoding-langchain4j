package com.zp.aicodinglangchain4j.rag;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class KnowledgeBaseService {

    private static final int CHUNK_SIZE = 420;
    private static final int CHUNK_OVERLAP = 80;
    private static final Pattern TOKEN_SPLITTER = Pattern.compile("[^\\p{IsAlphabetic}\\p{IsDigit}\\u4e00-\\u9fa5]+");

    private final JdbcTemplate jdbc;

    public KnowledgeBaseService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public KnowledgeDocument addDocument(String title, String content) {
        String cleanTitle = title == null || title.isBlank() ? "Untitled document" : title.trim();
        String cleanContent = content == null || content.isBlank() ? "" : content.trim().replaceAll("\\s+", " ");
        if (cleanContent.isBlank()) {
            throw new IllegalArgumentException("资料内容不能为空");
        }

        String docId = UUID.randomUUID().toString();
        Instant now = Instant.now();
        jdbc.update("INSERT INTO knowledge_document (id, title, content, created_at) VALUES (?, ?, ?, ?)",
                docId, cleanTitle, cleanContent, now);

        List<String> chunks = splitIntoChunks(cleanContent);
        for (int i = 0; i < chunks.size(); i++) {
            String chunkText = chunks.get(i);
            String chunkId = docId + "#" + i;
            jdbc.update("INSERT INTO knowledge_chunk (id, document_id, title, text, chunk_index) VALUES (?, ?, ?, ?, ?)",
                    chunkId, docId, cleanTitle, chunkText, i);
        }

        return new KnowledgeDocument(docId, cleanTitle, cleanContent, now);
    }

    public List<KnowledgeDocument> listDocuments() {
        return jdbc.query("SELECT id, title, content, created_at FROM knowledge_document ORDER BY created_at DESC",
                (rs, rowNum) -> new KnowledgeDocument(
                        rs.getString("id"),
                        rs.getString("title"),
                        rs.getString("content"),
                        rs.getTimestamp("created_at").toInstant()
                ));
    }

    public KnowledgeDocument getDocument(String id) {
        return jdbc.query("SELECT id, title, content, created_at FROM knowledge_document WHERE id = ?",
                rs -> {
                    if (!rs.next()) {
                        throw new NoSuchElementException("资料不存在");
                    }
                    return new KnowledgeDocument(
                            rs.getString("id"),
                            rs.getString("title"),
                            rs.getString("content"),
                            rs.getTimestamp("created_at").toInstant()
                    );
                }, id);
    }

    @Transactional
    public void deleteDocument(String id) {
        jdbc.update("DELETE FROM knowledge_chunk WHERE document_id = ?", id);
        int deleted = jdbc.update("DELETE FROM knowledge_document WHERE id = ?", id);
        if (deleted == 0) {
            throw new NoSuchElementException("资料不存在");
        }
    }

    public List<RetrievedSource> search(String query, int limit) {
        Set<String> queryTokens = tokenize(query);
        if (queryTokens.isEmpty() || limit <= 0) {
            return List.of();
        }

        List<ChunkRow> allChunks = jdbc.query(
                "SELECT id, document_id, title, text, chunk_index FROM knowledge_chunk",
                (rs, rowNum) -> new ChunkRow(
                        rs.getString("id"),
                        rs.getString("document_id"),
                        rs.getString("title"),
                        rs.getString("text"),
                        rs.getInt("chunk_index")
                ));

        return allChunks.stream()
                .map(chunk -> toSource(chunk, queryTokens))
                .filter(source -> source.score() > 0)
                .sorted(Comparator.comparingDouble(RetrievedSource::score).reversed())
                .limit(limit)
                .collect(Collectors.toList());
    }

    private RetrievedSource toSource(ChunkRow chunk, Set<String> queryTokens) {
        Set<String> chunkTokens = tokenize(chunk.title() + " " + chunk.text());
        long matches = queryTokens.stream().filter(chunkTokens::contains).count();
        double score = matches == 0 ? 0 : (double) matches / Math.sqrt(chunkTokens.size() + 1);
        return new RetrievedSource(chunk.documentId(), chunk.title(), chunk.text(), score);
    }

    private List<String> splitIntoChunks(String content) {
        List<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < content.length()) {
            int end = Math.min(content.length(), start + CHUNK_SIZE);
            String text = content.substring(start, end).trim();
            if (!text.isBlank()) {
                chunks.add(text);
            }
            if (end == content.length()) {
                break;
            }
            start = Math.max(end - CHUNK_OVERLAP, start + 1);
        }
        return chunks;
    }

    private static Set<String> tokenize(String text) {
        if (text == null || text.isBlank()) {
            return Set.of();
        }
        Set<String> tokens = new LinkedHashSet<>();
        String lowerText = text.toLowerCase(Locale.ROOT);
        for (String token : TOKEN_SPLITTER.split(lowerText)) {
            if (token.length() > 1) {
                tokens.add(token);
            }
        }
        addChineseBigrams(lowerText, tokens);
        return tokens;
    }

    private static void addChineseBigrams(String text, Set<String> tokens) {
        StringBuilder chineseRun = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);
            if (current >= '\u4e00' && current <= '\u9fa5') {
                chineseRun.append(current);
                continue;
            }
            addBigrams(chineseRun, tokens);
            chineseRun.setLength(0);
        }
        addBigrams(chineseRun, tokens);
    }

    private static void addBigrams(StringBuilder value, Set<String> tokens) {
        if (value.length() < 2) {
            return;
        }
        for (int i = 0; i < value.length() - 1; i++) {
            tokens.add(value.substring(i, i + 2));
        }
    }

    record ChunkRow(String id, String documentId, String title, String text, int chunkIndex) {
    }
}
