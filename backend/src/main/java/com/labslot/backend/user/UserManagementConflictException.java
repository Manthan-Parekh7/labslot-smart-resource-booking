package com.labslot.backend.user;

/**
 * Thrown when a user role or status change violates administrative safety invariants
 * (such as self-demotion, self-deactivation, or removing the last active administrator).
 */
public class UserManagementConflictException extends RuntimeException {

    public UserManagementConflictException(String message) {
        super(message);
    }
}
