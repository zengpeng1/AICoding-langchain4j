package com.zp.aicodinglangchain4j.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zp.aicodinglangchain4j.chat.ChatModel;
import com.zp.aicodinglangchain4j.chat.RagChatService;
import com.zp.aicodinglangchain4j.config.AiModelProperties;
import com.zp.aicodinglangchain4j.rag.KnowledgeBaseService;
import com.zp.aicodinglangchain4j.rag.KnowledgeDocument;
import com.zp.aicodinglangchain4j.rag.RetrievedSource;
import com.zp.aicodinglangchain4j.workspace.AutomationService;
import com.zp.aicodinglangchain4j.workspace.AutomationTask;
import com.zp.aicodinglangchain4j.workspace.ConversationService;
import com.zp.aicodinglangchain4j.workspace.ConversationMessage;
import com.zp.aicodinglangchain4j.workspace.ConversationSummary;
import com.zp.aicodinglangchain4j.workspace.PromptTemplate;
import com.zp.aicodinglangchain4j.workspace.PromptTemplateService;
import com.zp.aicodinglangchain4j.workspace.WorkspaceSettings;
import com.zp.aicodinglangchain4j.workspace.WorkspaceSettingsService;
import com.zp.aicodinglangchain4j.workspace.WorkspaceStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({
        ChatController.class,
        KnowledgeController.class,
        WorkspaceController.class,
        SettingsController.class,
        PromptController.class,
        AutomationController.class,
        ConversationController.class
})
class WorkspaceApiTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper objectMapper;

    @MockitoBean
    RagChatService chatService;

    @MockitoBean
    AiModelProperties aiModelProperties;

    @MockitoBean
    KnowledgeBaseService knowledgeBase;

    @MockitoBean
    WorkspaceSettingsService settingsService;

    @MockitoBean
    PromptTemplateService promptTemplateService;

    @MockitoBean
    AutomationService automationService;

    @MockitoBean
    ConversationService conversationService;

    @Test
    void streamEndpointMatchesFrontendPath() throws Exception {
        doAnswer(invocation -> {
            invocation.<java.util.function.Consumer<String>>getArgument(1).accept("hello");
            invocation.<java.util.function.Consumer<List<RetrievedSource>>>getArgument(2).accept(List.of());
            return null;
        }).when(chatService).stream(any(), any(), any(), any());

        mvc.perform(post("/api/chat/stream")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"hi","conversationId":"c1","modelId":"local","ragMode":"chat"}
                                """))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("event:token")))
                .andExpect(content().string(containsString("data:hello")))
                .andExpect(content().string(containsString("event:done")));
    }

    @Test
    void workspaceStatusReturnsRealRuntimeState() throws Exception {
        when(settingsService.status()).thenReturn(new WorkspaceStatus(
                3,
                2,
                "glm-4-flash",
                "auto",
                Instant.parse("2026-05-05T10:00:00Z"),
                "ready"
        ));

        mvc.perform(get("/api/workspace/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentCount").value(3))
                .andExpect(jsonPath("$.conversationCount").value(2))
                .andExpect(jsonPath("$.modelId").value("glm-4-flash"))
                .andExpect(jsonPath("$.ragMode").value("auto"))
                .andExpect(jsonPath("$.status").value("ready"));
    }

    @Test
    void settingsCanBeReadAndUpdated() throws Exception {
        WorkspaceSettings settings = new WorkspaceSettings("glm-4-flash", "auto", 4, 1.0, true);
        when(settingsService.get()).thenReturn(settings);
        when(settingsService.update(any())).thenReturn(settings);

        mvc.perform(get("/api/settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelId").value("glm-4-flash"))
                .andExpect(jsonPath("$.ragMode").value("auto"))
                .andExpect(jsonPath("$.retrievalLimit").value(4));

        mvc.perform(put("/api/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(settings)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.streamingEnabled").value(true));
    }

    @Test
    void knowledgeSupportsSearchDetailAndDelete() throws Exception {
        Instant createdAt = Instant.parse("2026-05-05T10:00:00Z");
        when(knowledgeBase.getDocument("doc-1")).thenReturn(new KnowledgeDocument("doc-1", "Doc", "content", createdAt));
        when(knowledgeBase.search("spring", 10)).thenReturn(List.of(new RetrievedSource("doc-1", "Doc", "Spring content", 0.5)));

        mvc.perform(get("/api/knowledge/doc-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("doc-1"))
                .andExpect(jsonPath("$.title").value("Doc"));

        mvc.perform(get("/api/knowledge/search").param("q", "spring").param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].documentId").value("doc-1"))
                .andExpect(jsonPath("$[0].excerpt").value("Spring content"));

        mvc.perform(delete("/api/knowledge/doc-1"))
                .andExpect(status().isNoContent());
    }

    @Test
    void promptsAutomationsAndConversationsExposeWorkspaceData() throws Exception {
        when(promptTemplateService.list()).thenReturn(List.of(new PromptTemplate(
                "rag-qa",
                "资料问答",
                "优先引用资料回答",
                "请基于资料回答用户问题。"
        )));
        when(automationService.list()).thenReturn(List.of(new AutomationTask(
                "auto-1",
                "每日资料检查",
                "knowledge-refresh",
                true,
                Instant.parse("2026-05-05T10:00:00Z")
        )));
        when(automationService.toggle(eq("auto-1"), eq(false))).thenReturn(new AutomationTask(
                "auto-1",
                "每日资料检查",
                "knowledge-refresh",
                false,
                Instant.parse("2026-05-05T10:00:00Z")
        ));
        when(conversationService.list()).thenReturn(List.of(new ConversationSummary(
                "c1",
                "你好",
                4,
                Instant.parse("2026-05-05T10:00:00Z")
        )));
        when(conversationService.messages("c1")).thenReturn(List.of(
                new ConversationMessage("user", "你好"),
                new ConversationMessage("assistant", "你好，有什么可以帮你？")
        ));

        mvc.perform(get("/api/prompts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("rag-qa"));

        mvc.perform(get("/api/automations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("auto-1"))
                .andExpect(jsonPath("$[0].enabled").value(true));

        mvc.perform(patch("/api/automations/auto-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        mvc.perform(get("/api/conversations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].conversationId").value("c1"));

        mvc.perform(get("/api/conversations/c1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].role").value("user"))
                .andExpect(jsonPath("$[1].role").value("assistant"));

        mvc.perform(delete("/api/conversations/c1"))
                .andExpect(status().isNoContent());
    }
}
