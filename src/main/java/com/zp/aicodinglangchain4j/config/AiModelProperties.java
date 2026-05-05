package com.zp.aicodinglangchain4j.config;

import com.zp.aicodinglangchain4j.chat.ChatModel;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "rag.ai")
public class AiModelProperties {

    private List<ChatModel> models = new ArrayList<>();

    public List<ChatModel> getModels() {
        return models;
    }

    public void setModels(List<ChatModel> models) {
        this.models = models == null ? new ArrayList<>() : models;
    }

    public List<ChatModel> availableModels() {
        List<ChatModel> configured = new ArrayList<>(models);
        if (configured.isEmpty()) {
            configured.add(new ChatModel("glm-4-flash", "GLM-4 Flash", "默认在线模型"));
        }
        if (configured.stream().noneMatch(m -> "local".equalsIgnoreCase(m.id()))) {
            configured.add(new ChatModel("local", "本地兜底", "不调用外部模型，只基于本地检索回答"));
        }
        return configured;
    }
}
