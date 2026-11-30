package com.eventsphere.controller;

import com.eventsphere.dto.common.PageRequests;
import com.eventsphere.dto.common.PageResponse;
import com.eventsphere.dto.user.UpdateUserRolesRequest;
import com.eventsphere.dto.user.UpdateUserStatusRequest;
import com.eventsphere.dto.user.UserResponse;
import com.eventsphere.entity.enums.RoleName;
import com.eventsphere.entity.enums.UserStatus;
import com.eventsphere.security.AppUserPrincipal;
import com.eventsphere.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Administration – users")
public class AdminUserController {

    private final UserService userService;

    public AdminUserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @Operation(summary = "Search users")
    public PageResponse<UserResponse> list(@RequestParam(required = false) String q,
                                           @RequestParam(required = false) UserStatus status,
                                           @RequestParam(required = false) RoleName role,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        return userService.search(q, status, role, PageRequests.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @GetMapping("/{userId}")
    public UserResponse get(@PathVariable UUID userId) {
        return userService.get(userId);
    }

    @PutMapping("/{userId}/status")
    @Operation(summary = "Activate, suspend or deactivate an account")
    public UserResponse updateStatus(@PathVariable UUID userId, @Valid @RequestBody UpdateUserStatusRequest request,
                                     @AuthenticationPrincipal AppUserPrincipal admin) {
        return userService.updateStatus(userId, request.status(), request.reason(), admin);
    }

    @PutMapping("/{userId}/roles")
    @Operation(summary = "Replace a user's roles")
    public UserResponse updateRoles(@PathVariable UUID userId, @Valid @RequestBody UpdateUserRolesRequest request,
                                    @AuthenticationPrincipal AppUserPrincipal admin) {
        return userService.updateRoles(userId, request.roles(), admin);
    }
}
