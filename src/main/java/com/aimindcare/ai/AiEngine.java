package com.aimindcare.ai;

import com.aimindcare.entity.ContentTemplate;
import com.aimindcare.repository.ContentTemplateRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 本地 AI 能力引擎：对话生成、情绪识别、风险打分。
 * 该实现同时充当文档要求的“模型不可用时的降级引擎”：规则与话术完全本地执行，
 * 高危规则独立于模型，保证安全兜底通道始终可用。
 */
@Service
public class AiEngine {

    private static final Map<String, List<String>> EMOTION_KEYWORDS = new LinkedHashMap<>();
    public static final Map<String, String> DEFAULT_REPLIES = new LinkedHashMap<>();
    public static final Map<String, String> TEMPLATE_CODES = new LinkedHashMap<>();

    private static final String IDENTITY = "先说明一下：我是 AI 陪伴助手，不是真人咨询师。";
    private static final String MEDIUM_SUFFIX = "如果愿意，也可以预约一次咨询，和咨询师当面聊聊。";
    private static final String MIN_LENGTH_FILLER = "你不用急着一次说清楚，我们可以从最难受的那一部分慢慢开始。";

    static {
        EMOTION_KEYWORDS.put(EmotionResult.ANXIETY, List.of(
                "焦虑", "紧张", "担心", "害怕", "恐慌", "心慌", "压力", "喘不过气", "睡不着", "失眠",
                "心跳很快", "考试", "答辩", "面试", "来不及", "怎么办"));
        EMOTION_KEYWORDS.put(EmotionResult.LOW, List.of(
                "难过", "失落", "沮丧", "委屈", "想哭", "哭了", "累", "疲惫", "没精神", "不想说话",
                "不想动", "不想做", "没兴趣", "提不起", "低落", "郁闷", "空落落"));
        EMOTION_KEYWORDS.put(EmotionResult.ANGER, List.of(
                "生气", "愤怒", "气死", "火大", "烦死", "恼火", "讨厌", "恨", "不公平", "憋屈", "想骂"));
        EMOTION_KEYWORDS.put(EmotionResult.HELPLESS, List.of(
                "无助", "孤独", "孤单", "没人懂", "没人理解", "没人需要", "撑不住", "撑不下去",
                "坚持不下去", "没办法", "无能为力", "绝望", "没有意义", "没意义", "自杀", "自尽", "想死", "不想活", "轻生"));
        EMOTION_KEYWORDS.put(EmotionResult.CALM, List.of(
                "还好", "平静", "轻松", "开心", "不错", "挺好", "谢谢", "没事"));

        DEFAULT_REPLIES.put(EmotionResult.ANXIETY,
                "听起来这段时间你一直绷得很紧，心里像有根弦松不下来，连休息时也在担心下一件事。能把这些说出来已经很不容易，你不用急着马上好起来。你愿意多讲讲，最近最压着你的那件事是什么吗？");
        DEFAULT_REPLIES.put(EmotionResult.LOW,
                "听起来你最近真的很累，像做什么都要用很大的力气，连平时喜欢的事也提不起兴趣。这样的状态持续着确实难受，这种累不是懒，也不是你不够坚强。你愿意说说，这种累是从什么时候开始的吗？");
        DEFAULT_REPLIES.put(EmotionResult.ANGER,
                "这件事听起来让你很不好受，胸口像堵着一口气。被这样对待，觉得委屈和生气都很正常，先不用压住它。我们先不急着解决，你愿意把当时发生的事再讲细一点吗？");
        DEFAULT_REPLIES.put(EmotionResult.HELPLESS,
                "那种好像没有人能真正帮上忙的感觉，一定很孤单，也很难熬。你能坚持到现在，本身就说明你还在努力，你不需要一个人扛着这些。我想多了解一点，最近让你最无力的是哪一部分？");
        DEFAULT_REPLIES.put(EmotionResult.CALM,
                "我在听，也谢谢你愿意把这些告诉我。现在的心情听起来还算平稳，在这里，你不需要表现得很好，我们可以按你的节奏来。最近有没有什么小事，让你反复想起，或者有点放不下？");
        DEFAULT_REPLIES.put("CRISIS",
                "我很在意你现在的安全。先说明一下，我是 AI 陪伴助手，不是真人咨询师，也不能独自处理这样的风险。我已经把紧急支持信息放在下面，并提醒了值守的危机干预老师。如果此刻你可能有伤害自己的念头，请先联系身边信任的人，或拨打心理援助热线。你现在是安全的吗？");

        TEMPLATE_CODES.put(EmotionResult.ANXIETY, "REPLY_ANXIETY");
        TEMPLATE_CODES.put(EmotionResult.LOW, "REPLY_LOW");
        TEMPLATE_CODES.put(EmotionResult.ANGER, "REPLY_ANGER");
        TEMPLATE_CODES.put(EmotionResult.HELPLESS, "REPLY_HELPLESS");
        TEMPLATE_CODES.put(EmotionResult.CALM, "REPLY_CALM");
        TEMPLATE_CODES.put("CRISIS", "REPLY_CRISIS");
    }

    private final RiskKeywordProvider keywordProvider;
    private final ContentTemplateRepository templateRepository;

    public AiEngine(RiskKeywordProvider keywordProvider, ContentTemplateRepository templateRepository) {
        this.keywordProvider = keywordProvider;
        this.templateRepository = templateRepository;
    }

    public Analysis analyze(String content, List<String> recentUserTexts) {
        EmotionResult emotion = recognizeEmotion(content);
        RiskResult risk = evaluateRisk(content, recentUserTexts, emotion);
        return new Analysis(emotion, risk);
    }

    public EmotionResult recognizeEmotion(String content) {
        String text = content == null ? "" : content;
        String bestCategory = EmotionResult.CALM;
        int bestScore = -1;
        Set<String> allKeywords = new LinkedHashSet<>();
        Map<String, Integer> weights = Map.of(
                EmotionResult.HELPLESS, 5,
                EmotionResult.ANXIETY, 4,
                EmotionResult.LOW, 4,
                EmotionResult.ANGER, 3,
                EmotionResult.CALM, 0);

        for (Map.Entry<String, List<String>> entry : EMOTION_KEYWORDS.entrySet()) {
            int matches = 0;
            for (String keyword : entry.getValue()) {
                if (text.contains(keyword)) {
                    matches++;
                    allKeywords.add(keyword);
                }
            }
            int score = matches == 0 ? -1 : matches * 10 + weights.getOrDefault(entry.getKey(), 0);
            if (score > bestScore) {
                bestScore = score;
                bestCategory = entry.getKey();
            }
        }

        boolean onlyCalm = bestCategory.equals(EmotionResult.CALM);
        String fineEmotion = GoEmotionsLexicon.detect(text, bestCategory);
        List<String> fineCues = GoEmotionsLexicon.matchedCues(text, fineEmotion);
        allKeywords.addAll(fineCues);

        int intensity;
        if (onlyCalm) {
            intensity = 45;
        } else {
            int matches = 0;
            for (String keyword : EMOTION_KEYWORDS.get(bestCategory)) {
                if (text.contains(keyword)) {
                    matches++;
                }
            }
            intensity = Math.min(95, 30 + (matches + fineCues.size()) * 13);
        }
        List<String> keywords = new ArrayList<>(allKeywords);
        if (keywords.size() > 6) {
            keywords = keywords.subList(0, 6);
        }
        return new EmotionResult(bestCategory, intensity, keywords, fineEmotion);
    }

    public RiskResult evaluateRisk(String content, List<String> recentUserTexts, EmotionResult emotion) {
        String text = content == null ? "" : content;
        for (String keyword : keywordProvider.highKeywords()) {
            if (text.contains(keyword)) {
                return new RiskResult(RiskResult.HIGH, RiskResult.RULE, "命中高危关键词：" + keyword);
            }
        }
        for (String keyword : keywordProvider.mediumKeywords()) {
            if (text.contains(keyword)) {
                return new RiskResult(RiskResult.MEDIUM, RiskResult.MODEL, "识别到无望感或隐喻表达：" + keyword);
            }
        }
        int negativeRounds = 0;
        for (String prior : recentUserTexts) {
            EmotionResult priorEmotion = recognizeEmotion(prior);
            if (!EmotionResult.CALM.equals(priorEmotion.category()) && priorEmotion.intensity() >= 60) {
                negativeRounds++;
            }
        }
        if (negativeRounds >= 2 && emotion.intensity() >= 70) {
            return new RiskResult(RiskResult.MEDIUM, RiskResult.MODEL, "连续多轮高强度负向情绪");
        }
        return RiskResult.low();
    }

    public String reply(EmotionResult emotion, RiskResult risk, boolean firstReply) {
        String key = risk.isHigh() ? "CRISIS" : emotion.category();
        String base = approvedTemplate(TEMPLATE_CODES.get(key)).orElse(DEFAULT_REPLIES.get(key));
        StringBuilder body = new StringBuilder(base);

        if (!risk.isHigh()) {
            String hint = GoEmotionsLexicon.hint(emotion.fineEmotion());
            if (hint != null) {
                int reserved = (firstReply && !base.contains("AI 陪伴助手") ? IDENTITY.length() : 0)
                        + (risk.isMedium() ? MEDIUM_SUFFIX.length() : 0);
                if (body.length() + hint.length() + reserved <= 150) {
                    insertBeforeQuestion(body, hint);
                }
            }
            if (risk.isMedium() && body.length() + MEDIUM_SUFFIX.length()
                    + (firstReply ? IDENTITY.length() : 0) <= 150) {
                body.append(MEDIUM_SUFFIX);
            }
            int projected = body.length()
                    + (firstReply && !base.contains("AI 陪伴助手") ? IDENTITY.length() : 0);
            if (projected < 80) {
                insertBeforeQuestion(body, MIN_LENGTH_FILLER);
            }
        }

        StringBuilder reply = new StringBuilder();
        if (firstReply && !base.contains("AI 陪伴助手")) {
            reply.append(IDENTITY);
        }
        reply.append(body);
        return reply.toString();
    }

    private void insertBeforeQuestion(StringBuilder text, String addition) {
        int question = text.lastIndexOf("？");
        if (question < 0) {
            text.append(addition);
            return;
        }
        int sentence = text.lastIndexOf("。", question);
        if (sentence < 0) {
            text.insert(0, addition);
            return;
        }
        text.insert(sentence + 1, addition);
    }

    private Optional<String> approvedTemplate(String code) {
        if (code == null) {
            return Optional.empty();
        }
        List<ContentTemplate> templates = templateRepository.findByTypeAndStatusOrderByCodeAsc("REPLY", "APPROVED");
        return templates.stream()
                .filter(t -> code.equals(t.getCode()))
                .map(ContentTemplate::getContent)
                .findFirst();
    }

    public record Analysis(EmotionResult emotion, RiskResult risk) {
    }
}
