package com.zp.aicodinglangchain4j.api;

import com.zp.aicodinglangchain4j.workspace.ConversationService;
import com.zp.aicodinglangchain4j.workspace.ConversationMessage;
import com.zp.aicodinglangchain4j.workspace.ConversationSummary;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/conversations")
public class ConversationController {

    private final ConversationService conversationService;

    public ConversationController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @GetMapping
    List<ConversationSummary> list() {
        return conversationService.list();
    }

    @GetMapping("/{conversationId}")
    List<ConversationMessage> messages(@PathVariable String conversationId) {
        return conversationService.messages(conversationId);
    }

    @DeleteMapping("/{conversationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String conversationId) {
        conversationService.delete(conversationId);
    }
}
