package com.aimindcare.web;

import com.aimindcare.common.ApiResponse;
import com.aimindcare.entity.MoodRecord;
import com.aimindcare.security.AuthContext;
import com.aimindcare.service.MoodService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/moods")
public class MoodController {
    private final MoodService moodService;

    public MoodController(MoodService moodService) {
        this.moodService = moodService;
    }

    @PostMapping
    public ApiResponse<Object> create(@RequestBody MoodRequest request) {
        MoodRecord record = moodService.create(AuthContext.get(), request.score(), request.tags(),
                request.note());
        return ApiResponse.ok(ApiResponse.view(
                "id", record.getId(),
                "score", record.getScore(),
                "tags", record.getTags() == null ? List.of() : record.getTags().split(","),
                "recordedAt", com.aimindcare.common.TimeUtil.fmt(record.getRecordedAt())));
    }

    @GetMapping
    public ApiResponse<Object> list() {
        return ApiResponse.ok(moodService.list(AuthContext.get()));
    }

    @GetMapping("/trend")
    public ApiResponse<Object> trend(@RequestParam(defaultValue = "week") String range) {
        return ApiResponse.ok(moodService.trend(AuthContext.get(), range));
    }

    public record MoodRequest(Integer score, List<String> tags, String note) {
    }
}
