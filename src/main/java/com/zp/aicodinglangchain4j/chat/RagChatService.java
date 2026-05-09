package com.zp.aicodinglangchain4j.chat;

import com.zp.aicodinglangchain4j.config.LangChain4jConfig;
import com.zp.aicodinglangchain4j.rag.KnowledgeBaseService;
import com.zp.aicodinglangchain4j.rag.RetrievedSource;
import com.zp.aicodinglangchain4j.workspace.PromptTemplateService;
import com.zp.aicodinglangchain4j.workspace.WorkspaceSettings;
import com.zp.aicodinglangchain4j.workspace.WorkspaceSettingsService;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.memory.ChatMemory;
import dev.langchain4j.memory.chat.MessageWindowChatMemory;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

@Service
public class RagChatService {

    private final KnowledgeBaseService knowledgeBase;
    private final OpenAiChatModel defaultChatModel;
    private final OpenAiStreamingChatModel streamingChatModel;
    private final MysqlChatMemoryStore memoryStore;
    private final LangChain4jConfig config;
    private final WorkspaceSettingsService settingsService;
    private final PromptTemplateService promptTemplateService;

    public RagChatService(KnowledgeBaseService knowledgeBase,
                          OpenAiChatModel defaultChatModel,
                          OpenAiStreamingChatModel streamingChatModel,
                          MysqlChatMemoryStore memoryStore,
                          LangChain4jConfig config,
                          WorkspaceSettingsService settingsService,
                          PromptTemplateService promptTemplateService) {
        this.knowledgeBase = knowledgeBase;
        this.defaultChatModel = defaultChatModel;
        this.streamingChatModel = streamingChatModel;
        this.memoryStore = memoryStore;
        this.config = config;
        this.settingsService = settingsService;
        this.promptTemplateService = promptTemplateService;
    }

    public ChatResponse_result ask(ChatRequest request) {
        String question = clean(request == null ? "" : request.message());
        if (question.isBlank()) {
            return new ChatResponse_result("请输入一个问题，我可以直接聊天，也可以基于资料库回答。", List.of());
        }

        WorkspaceSettings settings = settingsService.get();
        String conversationId = resolveConversationId(request);
        String modelId = modelId(request, settings);
        String ragMode = ragMode(request, settings);
        List<RetrievedSource> sources = retrieveSources(question, ragMode, retrievalLimit(request, settings));
        String promptText = buildPrompt(question, sources, request == null ? null : request.promptTemplateId());

        String answer;
        if ("local".equals(modelId)) {
            answer = localAnswer(question, sources);
        } else {
            ChatMemory chatMemory = getChatMemory(conversationId);
            List<dev.langchain4j.data.message.ChatMessage> modelMessages = messagesForModel(chatMemory, promptText);

            OpenAiChatModel model = "glm-4-flash".equals(modelId) ? defaultChatModel : config.buildChatModelForModelId(modelId);
            dev.langchain4j.model.chat.response.ChatResponse response = model.chat(modelMessages);
            String modelAnswer = response.aiMessage().text();
            chatMemory.add(UserMessage.from(question));
            chatMemory.add(response.aiMessage());

            answer = (modelAnswer == null || modelAnswer.isBlank()) ? localAnswer(question, sources) : modelAnswer;
        }

        return new ChatResponse_result(answer, sources);
    }

    public void stream(ChatRequest request,
                       Consumer<String> onToken,
                       Consumer<List<RetrievedSource>> onComplete,
                       Consumer<String> onError) {
        String question = clean(request == null ? "" : request.message());
        if (question.isBlank()) {
            onToken.accept("请输入一个问题，我可以直接聊天，也可以基于资料库回答。");
            onComplete.accept(List.of());
            return;
        }

        WorkspaceSettings settings = settingsService.get();
        String conversationId = resolveConversationId(request);
        String modelId = modelId(request, settings);
        String ragMode = ragMode(request, settings);
        List<RetrievedSource> sources = retrieveSources(question, ragMode, retrievalLimit(request, settings));

        if ("local".equals(modelId)) {
            onToken.accept(localAnswer(question, sources));
            onComplete.accept(sources);
            return;
        }

        String promptText = buildPrompt(question, sources, request == null ? null : request.promptTemplateId());
        ChatMemory chatMemory = getChatMemory(conversationId);
        List<dev.langchain4j.data.message.ChatMessage> modelMessages = messagesForModel(chatMemory, promptText);

        AtomicBoolean emitted = new AtomicBoolean(false);
        StringBuilder answer = new StringBuilder();

        OpenAiStreamingChatModel streamModel = "glm-4-flash".equals(modelId)
                ? streamingChatModel
                : config.buildStreamingModelForModelId(modelId);

        streamModel.chat(modelMessages, new StreamingChatResponseHandler() {
            @Override
            public void onPartialResponse(String partialResponse) {
                emitted.set(true);
                answer.append(partialResponse);
                onToken.accept(partialResponse);
            }

            @Override
            public void onCompleteResponse(dev.langchain4j.model.chat.response.ChatResponse response) {
                if (!emitted.get()) {
                    String fallback = localAnswer(question, sources);
                    answer.append(fallback);
                    onToken.accept(fallback);
                }
                if (answer.length() > 0) {
                    chatMemory.add(UserMessage.from(question));
                    chatMemory.add(AiMessage.from(answer.toString()));
                }
                onComplete.accept(sources);
            }

            @Override
            public void onError(Throwable error) {
                if (!emitted.get()) {
                    String fallback = localAnswer(question, sources);
                    answer.append(fallback);
                    onToken.accept(fallback);
                }
                if (answer.length() > 0) {
                    chatMemory.add(UserMessage.from(question));
                    chatMemory.add(AiMessage.from(answer.toString()));
                }
                onError.accept(error.getMessage() == null ? "流式响应失败" : error.getMessage());
            }
        });
    }

    private List<dev.langchain4j.data.message.ChatMessage> messagesForModel(ChatMemory chatMemory, String promptText) {
        List<dev.langchain4j.data.message.ChatMessage> messages = new ArrayList<>(chatMemory.messages());
        messages.add(UserMessage.from(promptText));
        return messages;
    }

    private ChatMemory getChatMemory(String conversationId) {
        return MessageWindowChatMemory.builder()
                .id(conversationId)
                .chatMemoryStore(memoryStore)
                .maxMessages(24)
                .build();
    }

    private List<RetrievedSource> retrieveSources(String question, String ragMode, int retrievalLimit) {
        if ("chat".equals(ragMode)) {
            return List.of();
        }
        int limit = "forced".equals(ragMode) ? Math.max(retrievalLimit, 6) : retrievalLimit;
        return knowledgeBase.search(question, limit);
    }

    private String buildPrompt(String question, List<RetrievedSource> sources, String promptTemplateId) {
        String templateInstruction = promptTemplateService.find(promptTemplateId)
                .map(template -> "\n当前 Prompt 模板：" + template.name() + "\n模板要求：" + template.instruction() + "\n")
                .orElse("");

        if (sources.isEmpty()) {
            return "你是一个自然、简洁、可靠的中文 AI 助手。请结合本次会话的历史消息回答；如果用户问到自己之前表达过的偏好、名字、选择或上下文，请优先从历史对话中找答案。"
                    + "用户可以自由聊天，不要求必须有资料库内容。"
                    + templateInstruction + "\n当前用户问题：" + question;
        }

        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一个 RAG 助手。请结合本次会话的历史消息回答。优先基于给定资料回答；如果资料不足，可以补充通用解释，但要明确哪些内容来自资料。\n");
        prompt.append(templateInstruction);
        prompt.append("当前用户问题：").append(question).append("\n\n资料：\n");
        for (int i = 0; i < sources.size(); i++) {
            RetrievedSource source = sources.get(i);
            prompt.append("[").append(i + 1).append("] ")
                    .append(source.title()).append(": ")
                    .append(source.excerpt()).append("\n");
        }
        return prompt.toString();
    }

    private String localAnswer(String question, List<RetrievedSource> sources) {
        if (sources.isEmpty()) {
            return "我现在可以直接聊天，但当前模型没有返回内容。你可以检查 API Key、模型额度或网络；也可以先添加资料，我会基于资料给出引用回答。";
        }
        RetrievedSource best = sources.get(0);
        return "根据《" + best.title() + "》，与“" + question + "”最相关的内容是：" + best.excerpt()
                + "\n\n我已列出引用来源，你可以继续追问细节或补充更多资料。";
    }

    private static String clean(String value) {
        return value == null ? "" : value.trim();
    }

    private static String modelId(ChatRequest request, WorkspaceSettings settings) {
        String modelId = clean(request == null ? "" : request.modelId()).toLowerCase();
        return modelId.isBlank() ? settings.modelId() : modelId;
    }

    private static String ragMode(ChatRequest request, WorkspaceSettings settings) {
        String ragMode = clean(request == null ? "" : request.ragMode()).toLowerCase();
        if ("chat".equals(ragMode) || "forced".equals(ragMode)) {
            return ragMode;
        }
        return settings.ragMode();
    }

    private static int retrievalLimit(ChatRequest request, WorkspaceSettings settings) {
        Integer limit = request == null ? null : request.retrievalLimit();
        if (limit == null || limit <= 0) {
            return settings.retrievalLimit();
        }
        return Math.max(1, Math.min(12, limit));
    }

    private static String resolveConversationId(ChatRequest request) {
        String id = clean(request == null ? "" : request.conversationId());
        return id.isBlank() ? "default" : id;
    }

    public record ChatResponse_result(String answer, List<RetrievedSource> sources) {
    }
}
