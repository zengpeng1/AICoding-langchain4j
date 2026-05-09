package com.zp.aicodinglangchain4j.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zp.aicodinglangchain4j.chat.ChatModel;
import com.zp.aicodinglangchain4j.chat.ChatRequest;
import com.zp.aicodinglangchain4j.chat.ChatResponse;
import com.zp.aicodinglangchain4j.chat.RagChatService;
import com.zp.aicodinglangchain4j.config.AiModelProperties;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final RagChatService chatService;
    private final ObjectMapper objectMapper;
    private final AiModelProperties aiModelProperties;

    public ChatController(RagChatService chatService, ObjectMapper objectMapper, AiModelProperties aiModelProperties) {
        this.chatService = chatService;
        this.objectMapper = objectMapper;
        this.aiModelProperties = aiModelProperties;
    }

    @GetMapping("/models")
    List<ChatModel> models() {
        return aiModelProperties.availableModels();
    }

    @PostMapping
    ChatResponse ask(@Valid @RequestBody ChatRequest request) {
        RagChatService.ChatResponse_result result = chatService.ask(request);
        return new ChatResponse(result.answer(), result.sources());
    }

    @PostMapping(path = {"/stream", "/"}, produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter stream(@Valid @RequestBody ChatRequest request) {
        SseEmitter emitter = new SseEmitter(120_000L);
        Thread worker = new Thread(() -> {
            try {
                chatService.stream(request,
                        token -> send(emitter, "token", token),
                        sources -> {
                            send(emitter, "sources", toJson(sources));
                            send(emitter, "done", "[DONE]");
                            emitter.complete();
                        },
                        error -> {
                            send(emitter, "error", error == null ? "流式响应失败" : error);
                            emitter.complete();
                        });
            } catch (RuntimeException ex) {
                send(emitter, "error", ex.getMessage() == null ? "流式响应失败" : ex.getMessage());
                emitter.complete();
            }
        });
        worker.setDaemon(true);
        worker.start();
        return emitter;
    }

    private void send(SseEmitter emitter, String event, String data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data));
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            return "[]";
        }
    }
}
