package com.chatapp.mapper;

import com.chatapp.dto.response.UserResponse;
import com.chatapp.dto.response.UserSummaryResponse;
import com.chatapp.entity.User;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {

    public UserResponse toResponse(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getUsername(), user.getCreatedAt());
    }

    public UserSummaryResponse toSummary(User user) {
        return new UserSummaryResponse(user.getId(), user.getUsername());
    }
}
