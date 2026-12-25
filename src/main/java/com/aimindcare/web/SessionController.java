package com.aimindcare.web;

import com.aimindcare.common.ApiResponse;
import com.aimindcare.common.TimeUtil;
import com.aimindcare.entity.AnonSession;
import com.aimindcare.entity.Message;
import com.aimindcare.security.AuthContext;
import com.aimindcare.security.Principal;
import com.aimindcare.service.AuthService;
import com.aimindcare.service.SessionService;
import com.aimindcare.service.TopicService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api")
public class SessionController {
    private final AuthService authService;
    private final SessionService sessionService;
    private final TopicService topicService;
    private final ObjectMapper objectMapper;

    public SessionController(AuthService authService, SessionService sessionService,
                             TopicService topicService, ObjectMapper objectMapper) {
        this.authService = authService;
        this.sessionService = sessionService;
        this.topicService = topicService;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/sessions")
    public ApiResponse<Object> create(@RequestBody SessionRequest request) {
        AuthService.TokenResult token = authService.anonymous(request.deviceKey());
        AnonSession session = sessionService.createOrResume(request.deviceKey());
        return ApiResponse.ok(ApiResponse.view(
                "token", token.token(),
                "session", ApiResponse.view(
                        "id", session.getId(),
                        "startedAt", TimeUtil.fmt(session.getStartedAt())),
                "messages", List.of()));
    }

    @GetMapping("/sessions/{id}/messages")
    public ApiResponse<Object> messages(@PathVariable Long id) {
        Principal principal = AuthContext.get();
        List<Message> messages = sessionService.history(id, principal);
        return ApiResponse.ok(ApiResponse.view(
                "sessionId", id,
                "messages", sessionService.messageViews(messages),
                "crisis", sessionService.crisisView(id, principal)));
    }

    @PostMapping("/sessions/{id}/messages")
    public ResponseEntity<StreamingResponseBody> send(@PathVariable Long id,
                                                      @RequestBody SendMessageRequest request) {
        Principal principal = AuthContext.get();
        SessionService.SendOutcome outcome = sessionService.send(id, request.content(), principal);

        StreamingResponseBody body = outputStream -> {
            String reply = (String) outcome.assistantMessage().get("content");
            for (String chunk : chunks(reply, 18)) {
                writeJson(outputStream, ApiResponse.view("type", "chunk", "text", chunk));
                try {
                    Thread.sleep(18);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            writeJson(outputStream, ApiResponse.view(
                    "type", "meta",
                    "userMessageId", outcome.userMessage().get("id"),
                    "messageId", outcome.assistantMessage().get("id"),
                    "content", reply,
                    "emotionCategory", outcome.emotionCategory(),
                    "emotionIntensity", outcome.emotionIntensity(),
                    "emotionKeywords", outcome.emotionKeywords(),
                    "riskLevel", outcome.riskLevel(),
                    "riskTriggerType", outcome.riskTriggerType(),
                    "firstReply", outcome.firstReply(),
                    "crisisCard", outcome.crisisCard(),
                    "selfHelp", outcome.selfHelp(),
                    "recommendAppointment", outcome.recommendAppointment(),
                    "riskEventId", outcome.riskEventId()));
        };
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/x-ndjson;charset=UTF-8"))
                .cacheControl(CacheControl.noStore())
                .header("X-Accel-Buffering", "no")
                .body(body);
    }

    @DeleteMapping("/sessions/{id}")
    public ApiResponse<Void> clear(@PathVariable Long id) {
        sessionService.clear(id, AuthContext.get());
        return ApiResponse.ok();
    }

    @GetMapping("/topics")
    public ApiResponse<Object> topics() {
        AuthContext.get();
        return ApiResponse.ok(topicService.list());
    }

    private void writeJson(OutputStream outputStream, Object value) throws java.io.IOException {
        outputStream.write(objectMapper.writeValueAsBytes(value));
        outputStream.write('\n');
        outputStream.flush();
    }

    private List<String> chunks(String text, int size) {
        List<String> chunks = new java.util.ArrayList<>();
        int[] codePoints = text.codePoints().toArray();
        StringBuilder current = new StringBuilder();
        int count = 0;
        for (int codePoint : codePoints) {
            current.appendCodePoint(codePoint);
            count++;
            if (count >= size) {
                chunks.add(current.toString());
                current.setLength(0);
                count = 0;
            }
        }
        if (current.length() > 0) {
            chunks.add(current.toString());
        }
        return chunks;
    }

    public record SessionRequest(String deviceKey) {
    }

    public record SendMessageRequest(String content) {
    }
}
