package com.aimindcare.service;

import com.aimindcare.common.ApiResponse.View;
import com.aimindcare.common.TimeUtil;
import com.aimindcare.entity.MoodRecord;
import com.aimindcare.entity.User;
import com.aimindcare.repository.MoodRecordRepository;
import com.aimindcare.repository.UserRepository;
import com.aimindcare.security.Principal;
import com.aimindcare.security.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MoodServiceTest {
    @Autowired
    private MoodService moodService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MoodRecordRepository moodRepository;

    private Principal principal;
    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setOpenid("test-openid");
        user.setNickname("测试来访者");
        user.setStatus("ACTIVE");
        user = userRepository.save(user);
        principal = new Principal(null, Role.USER, "device-test-0001", user.getId(), null, null,
                null, "测试来访者", null);
    }

    @Test
    void sevenDayTrendReportsExtremesAndGentleSummary() {
        int[] scores = {70, 55, 35, 80, 45, 30, 60};
        LocalDateTime today = TimeUtil.today().atTime(12, 0);
        for (int i = 0; i < scores.length; i++) {
            MoodRecord record = new MoodRecord();
            record.setUserId(user.getId());
            record.setScore(scores[i]);
            record.setTags("平静");
            record.setRecordedAt(today.minusDays(scores.length - 1 - i));
            moodRepository.save(record);
        }

        View trend = moodService.trend(principal, "week");
        assertEquals(7, trend.get("recordedDays"));
        assertEquals(2, trend.get("lowDays"));
        assertEquals(50, trend.get("fluctuation"));
        assertEquals(30, ((View) trend.get("lowest")).get("score"));
        assertEquals(80, ((View) trend.get("highest")).get("score"));
        String summary = (String) trend.get("summary");
        assertTrue(summary.contains("最低的一天"));
        assertFalse(summary.contains("恶化"));
    }

    @Test
    void moodNoteIsEncryptedAtRestAndDecryptedForOwner() {
        moodService.create(principal, 42, List.of("低落"), "今天有点累");
        MoodRecord stored = moodRepository.findByUserIdOrderByRecordedAtDesc(user.getId()).get(0);
        assertTrue(stored.getNote().startsWith("enc:v1:"));
        assertFalse(stored.getNote().contains("今天有点累"));

        List<View> list = moodService.list(principal);
        assertEquals("今天有点累", list.get(0).get("note"));
    }
}
