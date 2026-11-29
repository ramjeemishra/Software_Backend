package com.airplane.security;

import com.airplane.model.Role;

/** The authenticated principal stored in the security context. */
public record CurrentUser(Long id, String email, Role role) {
    public boolean isStaff() { return role != Role.CUSTOMER; }
}
