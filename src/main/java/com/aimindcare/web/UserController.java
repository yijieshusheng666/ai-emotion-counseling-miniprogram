package com.aimindcare.web;

import com.aimindcare.common.ApiResponse;
import com.aimindcare.security.AuthContext;
import com.aimindcare.service.AuthService;
import com.aimindcare.service.UserService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users/me")
public class UserController {
    private final UserService userService;
    private final AuthService authService;

    public UserController(UserService userService, AuthService authService) {
        this.userService = userService;
        this.authService = authService;
    }

    @GetMapping
    public ApiResponse<Object> me() {
        return ApiResponse.ok(userService.me(AuthContext.get()));
    }

    @PutMapping
    public ApiResponse<Object> bind(@RequestBody BindRequest request) {
        AuthService.TokenResult result = authService.bind(AuthContext.get(), request.nickname(),
                request.realName(), request.phone(), Boolean.TRUE.equals(request.linkSession()));
        return ApiResponse.ok(ApiResponse.view(
                "token", result.token(),
                "user", userService.me(result.principal())));
    }

    @GetMapping("/data")
    public ApiResponse<Object> export() {
        return ApiResponse.ok(userService.exportData(AuthContext.get()));
    }

    @DeleteMapping("/data")
    public ApiResponse<Object> delete() {
        return ApiResponse.ok(userService.deleteAll(AuthContext.get()));
    }

    public record BindRequest(String nickname, String realName, String phone, Boolean linkSession) {
    }
}
