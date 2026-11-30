package com.eventsphere.controller;

import com.eventsphere.dto.user.ChangePasswordRequest;
import com.eventsphere.dto.user.UpdateProfileRequest;
import com.eventsphere.dto.user.UserResponse;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users/me")
@Tag(name = "Profile")
public class ProfileController {

    private final UserService userService;

    public ProfileController(UserService userService) {
        this.userService = userService;
    }

    @PutMapping
    @Operation(summary = "Update own profile")
    public UserResponse update(@Valid @RequestBody UpdateProfileRequest request,
                               @AuthenticationPrincipal AppUserPrincipal actor) {
        return userService.updateProfile(actor.getId(), request);
    }

    @PostMapping("/password")
    @Operation(summary = "Change own password (signs out all sessions)")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request,
                                               @AuthenticationPrincipal AppUserPrincipal actor) {
        userService.changePassword(actor.getId(), request);
        return ResponseEntity.noContent().build();
    }
}
