package com.aimindcare.config;

import com.aimindcare.ai.AiEngine;
import com.aimindcare.ai.EmotionResult;
import com.aimindcare.common.TimeUtil;
import com.aimindcare.entity.*;
import com.aimindcare.repository.*;
import com.aimindcare.security.PasswordHasher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * 初始化机构、咨询师、排班、账号、内容模板与风险关键词。
 * 仅在对应数据表为空时写入，不覆盖已有业务数据。
 */
@Component
public class DataInitializer implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);
    public static final String DEMO_PASSWORD = "Mindcare@2026";

    private final OrganizationRepository organizationRepository;
    private final CounselorRepository counselorRepository;
    private final ScheduleSlotRepository slotRepository;
    private final AccountRepository accountRepository;
    private final ContentTemplateRepository templateRepository;
    private final RiskKeywordRepository keywordRepository;
    private final AppProperties properties;

    public DataInitializer(OrganizationRepository organizationRepository,
                           CounselorRepository counselorRepository,
                           ScheduleSlotRepository slotRepository,
                           AccountRepository accountRepository,
                           ContentTemplateRepository templateRepository,
                           RiskKeywordRepository keywordRepository,
                           AppProperties properties) {
        this.organizationRepository = organizationRepository;
        this.counselorRepository = counselorRepository;
        this.slotRepository = slotRepository;
        this.accountRepository = accountRepository;
        this.templateRepository = templateRepository;
        this.keywordRepository = keywordRepository;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(String... args) {
        Organization organization = seedOrganization();
        List<Counselor> counselors = seedCounselors(organization.getId());
        seedAccounts(organization.getId(), counselors);
        seedSlots(counselors);
        seedTemplates();
        seedRiskKeywords();
        log.info("初始化检查完成：机构 {} 个，咨询师 {} 位，排班时段 {} 个，账号 {} 个，内容模板 {} 个，风险关键词 {} 个",
                organizationRepository.count(), counselorRepository.count(), slotRepository.count(),
                accountRepository.count(), templateRepository.count(), keywordRepository.count());
    }

    private Organization seedOrganization() {
        List<Organization> organizations = organizationRepository.findAllByOrderByIdAsc();
        if (!organizations.isEmpty()) {
            return organizations.get(0);
        }
        Organization organization = new Organization();
        organization.setName("示例大学心理健康中心");
        organization.setStatus("ACTIVE");
        return organizationRepository.save(organization);
    }

    private List<Counselor> seedCounselors(Long orgId) {
        if (counselorRepository.count() > 0) {
            return counselorRepository.findAllByOrderByIdAsc();
        }
        createCounselor(orgId, "王宁", "副主任咨询师",
                "焦虑情绪,学业压力,睡眠困扰", "面询,视频",
                "从业十二年，长期关注高校学生情绪与压力议题，工作风格温和、稳定。",
                "应用心理学硕士；完成认知行为治疗（CBT）系统培训与督导。",
                "认知行为取向，结合正念练习。");
        createCounselor(orgId, "李静", "心理咨询师",
                "低落情绪,人际关系,自我探索", "面询,文字",
                "关注人与人之间的连接，也尊重每个人独处的节奏。",
                "国家二级心理咨询师；完成动力学取向长程培训。",
                "心理动力学取向，重视早期关系经验。");
        createCounselor(orgId, "陈默", "心理治疗师",
                "危机干预,创伤修复,情绪调节", "面询,视频",
                "专注危机干预与创伤修复，熟悉紧急情况下的稳定化工作。",
                "临床心理学硕士；完成危机干预与创伤治疗专项培训。",
                "创伤知情取向，注重安全感与稳定化。");
        createCounselor(orgId, "赵清", "心理咨询师",
                "家庭关系,人际沟通,压力管理", "面询",
                "相信沟通方式可以被看见、被练习，也愿意陪你慢慢尝试。",
                "社会工作硕士；完成家庭治疗与沟通分析培训。",
                "系统式取向，关注关系互动。");
        createCounselor(orgId, "周然", "实习咨询师",
                "适应问题,学业焦虑,睡眠", "文字,视频",
                "正在接受系统督导，愿意用耐心陪你梳理适应期的困扰。",
                "应用心理学本科；接受中心统一督导与培训。",
                "支持性取向，结合问题解决。");
        return counselorRepository.findAllByOrderByIdAsc();
    }

    private void createCounselor(Long orgId, String name, String title, String expertise, String methods,
                                 String intro, String training, String approach) {
        Counselor counselor = new Counselor();
        counselor.setName(name);
        counselor.setOrgId(orgId);
        counselor.setTitle(title);
        counselor.setExpertise(expertise);
        counselor.setMethods(methods);
        counselor.setIntro(intro);
        counselor.setTraining(training);
        counselor.setApproach(approach);
        counselor.setStatus("ACTIVE");
        counselorRepository.save(counselor);
    }

    private void seedAccounts(Long orgId, List<Counselor> counselors) {
        int index = 1;
        for (Counselor counselor : counselors) {
            String username = String.format("counselor%02d", index++);
            if (accountRepository.findByUsername(username).isEmpty()) {
                createAccount(username, counselor.getId(), orgId, "COUNSELOR", counselor.getName());
            }
        }
        if (accountRepository.findByUsername("crisis01").isEmpty()) {
            createAccount("crisis01", null, orgId, "CRISIS_SPECIALIST", "危机干预专员");
        }
        if (accountRepository.findByUsername("centeradmin").isEmpty()) {
            createAccount("centeradmin", null, orgId, "CENTER_ADMIN", "心理中心管理员");
        }
        if (accountRepository.findByUsername("sysadmin").isEmpty()) {
            createAccount("sysadmin", null, orgId, "SYSTEM_ADMIN", "系统管理员");
        }
    }

    private void createAccount(String username, Long counselorId, Long orgId, String role, String displayName) {
        Account account = new Account();
        account.setUsername(username);
        account.setPasswordHash(PasswordHasher.hash(DEMO_PASSWORD));
        account.setRole(role);
        account.setCounselorId(counselorId);
        account.setOrgId(orgId);
        account.setDisplayName(displayName);
        account.setStatus("ACTIVE");
        accountRepository.save(account);
    }

    private void seedSlots(List<Counselor> counselors) {
        if (slotRepository.count() > 0) {
            return;
        }
        LocalTime[][] times = {
                {LocalTime.of(9, 0), LocalTime.of(10, 0)},
                {LocalTime.of(10, 30), LocalTime.of(11, 30)},
                {LocalTime.of(14, 0), LocalTime.of(15, 0)},
                {LocalTime.of(15, 30), LocalTime.of(16, 30)}
        };
        LocalDateTime now = TimeUtil.now();
        for (Counselor counselor : counselors) {
            for (int day = 0; day < 21; day++) {
                LocalDate date = TimeUtil.today().plusDays(day);
                if (date.getDayOfWeek().getValue() == 7) {
                    continue;
                }
                for (LocalTime[] range : times) {
                    LocalDateTime start = date.atTime(range[0]);
                    LocalDateTime end = date.atTime(range[1]);
                    if (start.isBefore(now.plusHours(1))) {
                        continue;
                    }
                    ScheduleSlot slot = new ScheduleSlot();
                    slot.setCounselorId(counselor.getId());
                    slot.setStartAt(start);
                    slot.setEndAt(end);
                    slot.setCapacity(1);
                    slot.setBooked(0);
                    slot.setStatus("OPEN");
                    slotRepository.save(slot);
                }
            }
        }
    }

    private void seedTemplates() {
        if (templateRepository.count() > 0) {
            return;
        }
        String[][] replies = {
                {"REPLY_ANXIETY", AiEngine.DEFAULT_REPLIES.get(EmotionResult.ANXIETY)},
                {"REPLY_LOW", AiEngine.DEFAULT_REPLIES.get(EmotionResult.LOW)},
                {"REPLY_ANGER", AiEngine.DEFAULT_REPLIES.get(EmotionResult.ANGER)},
                {"REPLY_HELPLESS", AiEngine.DEFAULT_REPLIES.get(EmotionResult.HELPLESS)},
                {"REPLY_CALM", AiEngine.DEFAULT_REPLIES.get(EmotionResult.CALM)},
                {"REPLY_CRISIS", AiEngine.DEFAULT_REPLIES.get("CRISIS")}
        };
        for (String[] reply : replies) {
            createTemplate("REPLY", reply[0], reply[1]);
        }
        String[] topicCodes = {"TOPIC_PRESSURE", "TOPIC_SLEEP", "TOPIC_INTERPERSONAL", "TOPIC_STUDY"};
        List<AppProperties.Topic> topics = properties.getTopics();
        for (int i = 0; i < topics.size() && i < topicCodes.length; i++) {
            AppProperties.Topic topic = topics.get(i);
            createTemplate("TOPIC", topicCodes[i], topic.getTitle() + "|" + topic.getPrompt());
        }
    }

    private void createTemplate(String type, String code, String content) {
        ContentTemplate template = new ContentTemplate();
        template.setType(type);
        template.setCode(code);
        template.setContent(content);
        template.setStatus("APPROVED");
        template.setCreatedAt(TimeUtil.now());
        template.setUpdatedAt(TimeUtil.now());
        templateRepository.save(template);
    }

    private void seedRiskKeywords() {
        if (keywordRepository.count() > 0) {
            return;
        }
        for (String keyword : properties.getRisk().getHighKeywords()) {
            createKeyword(keyword, "HIGH");
        }
        for (String keyword : properties.getRisk().getMediumKeywords()) {
            createKeyword(keyword, "MEDIUM");
        }
    }

    private void createKeyword(String keyword, String level) {
        RiskKeyword entity = new RiskKeyword();
        entity.setKeyword(keyword);
        entity.setLevel(level);
        entity.setEnabled(true);
        entity.setCreatedAt(TimeUtil.now());
        keywordRepository.save(entity);
    }
}
