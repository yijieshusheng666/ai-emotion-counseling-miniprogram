package com.aimindcare.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "mindcare")
public class AppProperties {

    private Encryption encryption = new Encryption();
    private Crisis crisis = new Crisis();
    private Risk risk = new Risk();
    private List<Topic> topics = new ArrayList<>();
    private Reminder reminder = new Reminder();
    private Appointment appointment = new Appointment();
    private Note note = new Note();
    private Wechat wechat = new Wechat();

    @Getter
    @Setter
    public static class Encryption {
        private String keyPath = "./keys/master.key";
    }

    @Getter
    @Setter
    public static class Crisis {
        private String hotline;
        private String campusAddress;
        private String campusPhone;
        private String emergency;
    }

    @Getter
    @Setter
    public static class Risk {
        private List<String> highKeywords = new ArrayList<>();
        private List<String> mediumKeywords = new ArrayList<>();
    }

    @Getter
    @Setter
    public static class Topic {
        private String title;
        private String prompt;
    }

    @Getter
    @Setter
    public static class Reminder {
        private List<Integer> hoursBefore = new ArrayList<>();
    }

    @Getter
    @Setter
    public static class Appointment {
        private int acceptTimeoutHours = 24;
        private int autoCancelHours = 48;
        private int cancelFreeHours = 24;
        private int restrictionDays = 7;
        private int lateCancelLimit = 3;
        private int lateCancelWindowDays = 30;
    }

    @Getter
    @Setter
    public static class Note {
        /** 是否允许来访者查看本人咨询纪要摘要（机构可配置） */
        private boolean userSummaryVisible = true;
    }

    @Getter
    @Setter
    public static class Wechat {
        private String appId;
        private String appSecret;

        public boolean configured() {
            return appId != null && !appId.isBlank() && appSecret != null && !appSecret.isBlank();
        }
    }
}
