package com.zp.aicodinglangchain4j.api;

import com.zp.aicodinglangchain4j.workspace.WorkspaceSettingsService;
import com.zp.aicodinglangchain4j.workspace.WorkspaceStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/workspace")
public class WorkspaceController {

    private final WorkspaceSettingsService settingsService;

    public WorkspaceController(WorkspaceSettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping("/status")
    WorkspaceStatus status() {
        return settingsService.status();
    }
}
