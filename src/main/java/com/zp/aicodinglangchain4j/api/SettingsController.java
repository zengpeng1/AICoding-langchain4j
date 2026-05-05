package com.zp.aicodinglangchain4j.api;

import com.zp.aicodinglangchain4j.workspace.WorkspaceSettings;
import com.zp.aicodinglangchain4j.workspace.WorkspaceSettingsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private final WorkspaceSettingsService settingsService;

    public SettingsController(WorkspaceSettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    WorkspaceSettings get() {
        return settingsService.get();
    }

    @PutMapping
    WorkspaceSettings update(@RequestBody WorkspaceSettings settings) {
        return settingsService.update(settings);
    }
}
