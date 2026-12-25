package com.aimindcare.web;

import com.aimindcare.common.ApiResponse;
import com.aimindcare.security.AuthContext;
import com.aimindcare.service.ConsentService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/consents")
public class ConsentController {
    private final ConsentService consentService;

    public ConsentController(ConsentService consentService) {
        this.consentService = consentService;
    }

    @PutMapping
    public ApiResponse<Object> update(@RequestBody ConsentRequest request) {
        return ApiResponse.ok(consentService.update(AuthContext.get(), request.counselorId(),
                request.scope(), Boolean.TRUE.equals(request.granted())));
    }

    @GetMapping
    public ApiResponse<Object> list() {
        return ApiResponse.ok(consentService.list(AuthContext.get()));
    }

    public record ConsentRequest(Long counselorId, String scope, Boolean granted) {
    }
}
