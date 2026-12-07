package com.tos.TeamOS.collaboration.controller;

import com.tos.TeamOS.collaboration.dto.ActivityEventResponse;
import com.tos.TeamOS.collaboration.service.ActivityService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class ActivityController {

    private final ActivityService activityService;

    public ActivityController(ActivityService activityService) {
        this.activityService = activityService;
    }

    @GetMapping("/workspaces/{workspaceId}/activity")
    public List<ActivityEventResponse> getWorkspaceActivity(
            @PathVariable Long workspaceId,
            Authentication authentication) {
        return activityService.getWorkspaceActivity(workspaceId, authentication.getName());
    }

    @GetMapping("/projects/{projectId}/activity")
    public List<ActivityEventResponse> getProjectActivity(
            @PathVariable Long projectId,
            Authentication authentication) {
        return activityService.getProjectActivity(projectId, authentication.getName());
    }
}
