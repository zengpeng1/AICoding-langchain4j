package com.zp.aicodinglangchain4j.api;

import com.zp.aicodinglangchain4j.workspace.PromptTemplate;
import com.zp.aicodinglangchain4j.workspace.PromptTemplateService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/prompts")
public class PromptController {

    private final PromptTemplateService promptTemplateService;

    public PromptController(PromptTemplateService promptTemplateService) {
        this.promptTemplateService = promptTemplateService;
    }

    @GetMapping
    List<PromptTemplate> list() {
        return promptTemplateService.list();
    }
}
