package com.aimindcare.web;

import com.aimindcare.common.ApiResponse;
import com.aimindcare.security.AuthContext;
import com.aimindcare.service.CounselNoteService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/counsel-notes")
public class CounselNoteController {
    private final CounselNoteService noteService;

    public CounselNoteController(CounselNoteService noteService) {
        this.noteService = noteService;
    }

    @PostMapping
    public ApiResponse<Object> create(@RequestBody NoteRequest request) {
        return ApiResponse.ok(noteService.create(AuthContext.get(), request.appointmentId(), request.summary()));
    }

    @GetMapping("/mine")
    public ApiResponse<Object> mine() {
        return ApiResponse.ok(noteService.listMine(AuthContext.get()));
    }

    @GetMapping
    public ApiResponse<Object> get(@RequestParam Long appointmentId) {
        return ApiResponse.ok(noteService.get(AuthContext.get(), appointmentId));
    }

    public record NoteRequest(Long appointmentId, String summary) {
    }
}
