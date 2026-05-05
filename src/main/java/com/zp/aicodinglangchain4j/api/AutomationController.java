package com.zp.aicodinglangchain4j.api;

import com.zp.aicodinglangchain4j.workspace.AutomationService;
import com.zp.aicodinglangchain4j.workspace.AutomationTask;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/automations")
public class AutomationController {

    private final AutomationService automationService;

    public AutomationController(AutomationService automationService) {
        this.automationService = automationService;
    }

    @GetMapping
    List<AutomationTask> list() {
        return automationService.list();
    }

    @PostMapping
    AutomationTask create(@RequestBody AutomationService.AutomationTaskRequest request) {
        return automationService.create(request);
    }

    @PatchMapping("/{id}")
    AutomationTask toggle(@PathVariable String id, @RequestBody ToggleRequest request) {
        return automationService.toggle(id, request.enabled());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String id) {
        automationService.delete(id);
    }

    public record ToggleRequest(boolean enabled) {
    }
}
