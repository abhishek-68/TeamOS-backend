package com.tos.TeamOS.collaboration.service;

import com.tos.TeamOS.collaboration.dto.ActivityEventResponse;
import com.tos.TeamOS.collaboration.event.TeamActivityEvent;

import java.util.List;

public interface ActivityService {

    ActivityEventResponse recordActivity(TeamActivityEvent event);

    List<ActivityEventResponse> getWorkspaceActivity(Long workspaceId, String authenticatedEmail);

    List<ActivityEventResponse> getProjectActivity(Long projectId, String authenticatedEmail);
}
