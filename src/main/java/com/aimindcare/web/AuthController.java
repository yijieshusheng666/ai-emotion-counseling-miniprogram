package com.aimindcare.web;

import com.aimindcare.common.ApiResponse;
import com.aimindcare.common.TimeUtil;
import com.aimindcare.entity.AnonSession;
import com.aimindcare.security.AuthContext;
import com.aimindcare.security.Principal;
import com.aimindcare.service.AuthService;
import com.aimindcare.service.SessionService;
import com.aimindcare.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final UserService userService;
    private final SessionService sessionService;

    public AuthController(AuthService authService, UserService userService, SessionService sessionService) {
        this.authService = authService;
        this.userService = userService;
        this.sessionService = sessionService;
    }

    @PostMapping("/login")
    public ApiResponse<Object> login(@RequestBody LoginRequest request) {
        AuthService.TokenResult result = authService.login(request.username(), request.password());
        Principal p = result.principal();
        return ApiResponse.ok(ApiResponse.view(
                "token", result.token(),
                "role", p.role().name(),
                "displayName", p.displayName(),
                "username", p.username(),
                "counselorId", p.counselorId(),
                "orgId", p.orgId()));
    }

    @PostMapping("/wechat")
    public ApiResponse<Object> wechat(@RequestBody WechatLoginRequest request) {
        AuthService.TokenResult result = authService.wechatLogin(request.code(), request.deviceKey());
        AnonSession session = sessionService.createOrResume(request.deviceKey());
        return ApiResponse.ok(ApiResponse.view(
                "token", result.token(),
                "session", ApiResponse.view(
                        "id", session.getId(),
                        "startedAt", TimeUtil.fmt(session.getStartedAt())),
                "user", userService.me(result.principal())));
    }

    @GetMapping("/me")
    public ApiResponse<Object> me() {
        return ApiResponse.ok(userService.me(AuthContext.get()));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            authService.logout(header.substring(7));
        }
        AuthContext.clear();
        return ApiResponse.ok();
    }

    public record LoginRequest(String username, String password) {
    }

    public record WechatLoginRequest(String code, String deviceKey) {
    }
}
