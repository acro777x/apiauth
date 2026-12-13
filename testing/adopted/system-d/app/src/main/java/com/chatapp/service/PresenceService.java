package com.chatapp.service;

import com.chatapp.dto.response.UserSummaryResponse;

import java.util.List;

public interface PresenceService {

    void markOnline(Long userId);

    void markOffline(Long userId);

    List<UserSummaryResponse> listOnlineUsers();
}
