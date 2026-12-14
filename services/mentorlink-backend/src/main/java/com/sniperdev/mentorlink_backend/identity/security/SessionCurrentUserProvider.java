package com.sniperdev.mentorlink_backend.identity.security;

import com.sniperdev.mentorlink_backend.security.CurrentUser;
import com.sniperdev.mentorlink_backend.security.CurrentUserProvider;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class SessionCurrentUserProvider implements CurrentUserProvider {

    @Override
    public CurrentUser getCurrentUser() {
        AccountPrincipal principal = (AccountPrincipal) SecurityContextHolder.getContext()
                .getAuthentication()
                .getPrincipal();

        return new CurrentUser(principal.getId(), principal.getRole());
    }
}
