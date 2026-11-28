package com.company.santa.config;

import com.company.santa.domain.Role;

/**
 * The authenticated principal stored in the security context for each request.
 */
public record AuthUser(Long id, String empCode, String name, Role role) {
}
