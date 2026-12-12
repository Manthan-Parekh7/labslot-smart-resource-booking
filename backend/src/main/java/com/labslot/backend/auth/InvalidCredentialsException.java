package com.labslot.backend.auth;

/**
 * Thrown when login fails due to unknown email, wrong password, or a disabled account.
 * Uses a generic message so account existence and status are not leaked.
 */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid email or password");
    }
}
