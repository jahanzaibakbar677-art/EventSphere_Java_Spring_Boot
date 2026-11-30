package com.eventsphere.dto.auth;

import com.eventsphere.validation.StrongPassword;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @StrongPassword String password,
        @NotBlank @Size(max = 150) String fullName,
        @Pattern(regexp = "^[+0-9 ()-]{6,30}$", message = "must be a valid phone number") String phone) {

    @Override
    public String toString() {
        return "RegisterRequest[email=" + email + ", password=****]";
    }
}
