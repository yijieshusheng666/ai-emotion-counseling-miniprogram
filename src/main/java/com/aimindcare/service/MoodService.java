package com.aimindcare.service;

import com.aimindcare.common.ApiResponse.View;
import com.aimindcare.common.BusinessException;
import com.aimindcare.common.TimeUtil;
import com.aimindcare.entity.MoodRecord;
import com.aimindcare.repository.MoodRecordRepository;
import com.aimindcare.security.Principal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class MoodService {
    private static final Set<String> TAGS = Set.of("焦虑", "低落", "愤怒", "平静", "无助");

    private final MoodRecordRepository repository;
    private final EncryptionService encryptionService;
    private final AuditService auditService;

    public MoodService(MoodRecordRepository repository, EncryptionService encryptionService,
                       AuditService auditService) {
        this.repository = repository;
        this.encryptionService = encryptionService;
        this.auditService = auditService;
    }

    @Transactional
    public MoodRecord create(Principal principal, Integer score, List<String> tags, String note) {
        if (principal == null || !principal.isUser() || principal.userId() == null) {
            throw BusinessException.forbidden("请先完成身份绑定后再记录情绪");
        }
        if (score == null || score < 0 || score > 100) {
            throw BusinessException.badRequest("情绪分值需在 0 到 100 之间");
        }
        List<String> normalized = new ArrayList<>();
        if (tags != null) {
            for (String tag : tags) {
                if (tag == null || tag.isBlank()) {
                    continue;
                }
                String value = tag.trim();
                if (!TAGS.contains(value)) {
                    throw BusinessException.badRequest("情绪标签不在允许范围内");
                }
                if (!normalized.contains(value)) {
                    normalized.add(value);
                }
            }
        }
        if (note != null && note.length() > 1000) {
            throw BusinessException.badRequest("描述不能超过 1000 个字符");
        }
        MoodRecord record = new MoodRecord();
        record.setUserId(principal.userId());
        record.setScore(score);
        record.setTags(String.join(",", normalized));
        record.setNote(note == null || note.isBlank() ? null : encryptionService.encrypt(note.trim()));
        record.setRecordedAt(TimeUtil.now());
        MoodRecord saved = repository.save(record);
        auditService.log("MOOD_CREATE", "mood_record", saved.getId(), "score=" + score);
        return saved;
    }

    public List<View> list(Principal principal) {
        requireUser(principal);
        List<View> views = new ArrayList<>();
        for (MoodRecord record : repository.findByUserIdOrderByRecordedAtDesc(principal.userId())) {
            views.add(View.of(
                    "id", record.getId(),
                    "score", record.getScore(),
                    "tags", splitTags(record.getTags()),
                    "note", encryptionService.decrypt(record.getNote()),
                    "recordedAt", TimeUtil.fmt(record.getRecordedAt())));
        }
        return views;
    }

    public View trend(Principal principal, String range) {
        requireUser(principal);
        int days = "month".equalsIgnoreCase(range) ? 30 : 7;
        LocalDate endDate = TimeUtil.today();
        LocalDate startDate = endDate.minusDays(days - 1L);
        LocalDateTime from = TimeUtil.startOfDay(startDate);
        LocalDateTime to = TimeUtil.startOfDay(endDate.plusDays(1));
        List<MoodRecord> records = repository
                .findByUserIdAndRecordedAtBetweenOrderByRecordedAtAsc(principal.userId(), from, to);

        Map<LocalDate, List<MoodRecord>> byDay = new LinkedHashMap<>();
        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            byDay.put(date, new ArrayList<>());
        }
        for (MoodRecord record : records) {
            LocalDate date = record.getRecordedAt().toLocalDate();
            byDay.computeIfAbsent(date, key -> new ArrayList<>()).add(record);
        }

        List<View> points = new ArrayList<>();
        View lowest = null;
        View highest = null;
        int recordedDays = 0;
        int lowDays = 0;
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        int lowestAvg = Integer.MAX_VALUE;
        int highestAvg = Integer.MIN_VALUE;
        for (Map.Entry<LocalDate, List<MoodRecord>> entry : byDay.entrySet()) {
            List<MoodRecord> dayRecords = entry.getValue();
            if (dayRecords.isEmpty()) {
                points.add(View.of("date", TimeUtil.fmtDate(entry.getKey()), "count", 0, "avg", null));
                continue;
            }
            recordedDays++;
            int sum = 0;
            int dayMin = Integer.MAX_VALUE;
            int dayMax = Integer.MIN_VALUE;
            for (MoodRecord record : dayRecords) {
                sum += record.getScore();
                dayMin = Math.min(dayMin, record.getScore());
                dayMax = Math.max(dayMax, record.getScore());
            }
            int avg = Math.round((float) sum / dayRecords.size());
            min = Math.min(min, dayMin);
            max = Math.max(max, dayMax);
            View point = View.of(
                    "date", TimeUtil.fmtDate(entry.getKey()),
                    "count", dayRecords.size(),
                    "avg", avg,
                    "min", dayMin,
                    "max", dayMax);
            points.add(point);
            if (avg < 40) {
                lowDays++;
            }
            if (avg < lowestAvg) {
                lowestAvg = avg;
                lowest = View.of("date", TimeUtil.fmtDate(entry.getKey()), "score", avg);
            }
            if (avg > highestAvg) {
                highestAvg = avg;
                highest = View.of("date", TimeUtil.fmtDate(entry.getKey()), "score", avg);
            }
        }

        String summary;
        if (recordedDays == 0) {
            summary = "这段时间还没有情绪记录。可以从今天开始，记录一次此刻的感受。";
        } else {
            String period = days == 7 ? "这周" : "最近三十天";
            summary = period + "共记录 " + recordedDays + " 天，情绪分值在 " + min + " 到 " + max
                    + " 之间波动，最低的一天是 " + lowest.get("date") + "。";
            if (lowDays > 0) {
                summary += period + "有 " + lowDays + " 天记录到较低的情绪分值，如果愿意，可以和咨询师聊聊。";
            }
        }

        return View.of(
                "range", days == 7 ? "week" : "month",
                "from", TimeUtil.fmtDate(startDate),
                "to", TimeUtil.fmtDate(endDate),
                "points", points,
                "recordedDays", recordedDays,
                "lowDays", lowDays,
                "fluctuation", recordedDays == 0 ? 0 : max - min,
                "lowest", lowest,
                "highest", highest,
                "summary", summary);
    }

    private List<String> splitTags(String tags) {
        if (tags == null || tags.isBlank()) {
            return List.of();
        }
        return List.of(tags.split(","));
    }

    private void requireUser(Principal principal) {
        if (principal == null || !principal.isUser() || principal.userId() == null) {
            throw BusinessException.forbidden("请先完成身份绑定后再使用该功能");
        }
    }
}
