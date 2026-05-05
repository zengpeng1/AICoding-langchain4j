package com.zp.aicodinglangchain4j.workspace;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class PromptTemplateService {

    private final JdbcTemplate jdbc;

    public PromptTemplateService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<PromptTemplate> list() {
        List<PromptTemplate> templates = jdbc.query("""
                SELECT id, name, description, instruction
                FROM prompt_template
                ORDER BY sort_order, name
                """, (rs, rowNum) -> new PromptTemplate(
                rs.getString("id"),
                rs.getString("name"),
                rs.getString("description"),
                rs.getString("instruction")
        ));
        return templates.isEmpty() ? defaults() : templates;
    }

    public Optional<PromptTemplate> find(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return list().stream().filter(template -> template.id().equalsIgnoreCase(id.trim())).findFirst();
    }

    private List<PromptTemplate> defaults() {
        return List.of(
                new PromptTemplate("rag-qa", "资料问答", "优先引用命中的资料片段", "优先基于资料回答，必要时说明哪些内容来自资料。"),
                new PromptTemplate("plan-review", "方案评审", "输出风险、取舍和下一步", "从目标、风险、取舍、执行步骤四个角度组织回答。"),
                new PromptTemplate("code-helper", "代码助手", "按工程任务拆解回答", "用工程化方式回答，给出关键文件、改动点和验证方式。")
        );
    }
}
