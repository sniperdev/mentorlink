package com.sniperdev.mentorlink_backend.auth.dto;

import com.sniperdev.mentorlink_backend.users.model.User;
import com.sniperdev.mentorlink_backend.users.model.UserRole;
import com.sniperdev.mentorlink_backend.users.model.UserStatus;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

public record CurrentUserResponse (
        UUID id,
        String email,
        String firstName,
        String lastName,
        List<UserRole> roles,
        UserStatus status
) {
    public static CurrentUserResponse from(User user) {
        return new CurrentUserResponse(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName(), Collections.singletonList(user.getRole()), user.getStatus());
    }
}
