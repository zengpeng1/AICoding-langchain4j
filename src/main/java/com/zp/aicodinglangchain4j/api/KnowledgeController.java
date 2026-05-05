package com.zp.aicodinglangchain4j.api;

import com.zp.aicodinglangchain4j.rag.KnowledgeBaseService;
import com.zp.aicodinglangchain4j.rag.KnowledgeDocument;
import com.zp.aicodinglangchain4j.rag.RetrievedSource;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/knowledge")
public class KnowledgeController {

    private final KnowledgeBaseService knowledgeBase;

    public KnowledgeController(KnowledgeBaseService knowledgeBase) {
        this.knowledgeBase = knowledgeBase;
    }

    @GetMapping
    List<KnowledgeDocument> list() {
        return knowledgeBase.listDocuments();
    }

    @GetMapping("/{id}")
    KnowledgeDocument get(@PathVariable String id) {
        return knowledgeBase.getDocument(id);
    }

    @GetMapping("/search")
    List<RetrievedSource> search(@RequestParam("q") String query,
                                 @RequestParam(defaultValue = "6") int limit) {
        return knowledgeBase.search(query, Math.max(1, Math.min(20, limit)));
    }

    @PostMapping
    KnowledgeDocument create(@Valid @RequestBody KnowledgeRequest request) {
        return knowledgeBase.addDocument(request.title(), request.content());
    }

    @PostMapping("/upload")
    KnowledgeDocument upload(@RequestParam("file") MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请选择要上传的文件");
        }
        String filename = file.getOriginalFilename() == null || file.getOriginalFilename().isBlank()
                ? "Uploaded document"
                : file.getOriginalFilename();
        if (!isSupportedTextFile(filename, file.getContentType())) {
            throw new IllegalArgumentException("仅支持 txt、md、csv、json、log 等文本文件");
        }
        String content = new String(file.getBytes(), StandardCharsets.UTF_8);
        return knowledgeBase.addDocument(filename, content);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String id) {
        knowledgeBase.deleteDocument(id);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorResponse badRequest(IllegalArgumentException ex) {
        return new ErrorResponse(ex.getMessage());
    }

    private boolean isSupportedTextFile(String filename, String contentType) {
        String lowerName = filename.toLowerCase();
        return lowerName.endsWith(".txt")
                || lowerName.endsWith(".md")
                || lowerName.endsWith(".csv")
                || lowerName.endsWith(".json")
                || lowerName.endsWith(".log")
                || lowerName.endsWith(".yml")
                || lowerName.endsWith(".yaml")
                || (contentType != null && contentType.startsWith("text/"));
    }

    public record KnowledgeRequest(String title, String content) {
    }

    public record ErrorResponse(String message) {
    }
}
