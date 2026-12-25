package com.aimindcare.web;

import com.aimindcare.common.ApiResponse;
import com.aimindcare.security.AuthContext;
import com.aimindcare.service.CounselorService;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/counselors")
public class CounselorController {
    private final CounselorService counselorService;

    public CounselorController(CounselorService counselorService) {
        this.counselorService = counselorService;
    }

    @GetMapping
    public ApiResponse<Object> list(@RequestParam(required = false) String expertise,
                                    @RequestParam(required = false) LocalDate availableDate) {
        AuthContext.get();
        return ApiResponse.ok(counselorService.list(expertise, availableDate));
    }

    @GetMapping("/{id}")
    public ApiResponse<Object> detail(@PathVariable Long id) {
        AuthContext.get();
        return ApiResponse.ok(counselorService.detail(id));
    }
}
