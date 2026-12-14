package com.sniperdev.mentorlink_backend.security;

import com.sniperdev.mentorlink_backend.users.model.UserRole;

import java.util.UUID;

public record CurrentUser(
        UUID id,
        UserRole role
) {
}
