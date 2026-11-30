package com.eventsphere.dto.user;

import com.eventsphere.validation.StrongPassword;
import jakarta.validation.constraints.NotBlank;

public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank @StrongPassword String newPassword) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[****]";
    }
}
