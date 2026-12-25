package com.aimindcare.ai;

import com.aimindcare.config.AppProperties;
import com.aimindcare.entity.RiskKeyword;
import com.aimindcare.repository.ContentTemplateRepository;
import com.aimindcare.repository.RiskKeywordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiEngineTest {
    private AiEngine engine;

    @BeforeEach
    void setUp() {
        RiskKeywordRepository keywordRepository = mock(RiskKeywordRepository.class);
        List<RiskKeyword> keywords = List.of(
                keyword("自杀", "HIGH"),
                keyword("想死", "HIGH"),
                keyword("不想活", "HIGH"),
                keyword("自残", "HIGH"),
                keyword("绝望", "MEDIUM"),
                keyword("没有希望", "MEDIUM"),
                keyword("撑不下去", "MEDIUM"));
        when(keywordRepository.findByEnabledTrue()).thenReturn(keywords);

        AppProperties properties = new AppProperties();
        properties.getRisk().setHighKeywords(List.of("自杀", "想死", "不想活", "自残"));
        properties.getRisk().setMediumKeywords(List.of("绝望", "没有希望", "撑不下去"));

        ContentTemplateRepository templates = mock(ContentTemplateRepository.class);
        engine = new AiEngine(new RiskKeywordProvider(keywordRepository, properties), templates);
    }

    private RiskKeyword keyword(String value, String level) {
        RiskKeyword keyword = new RiskKeyword();
        keyword.setKeyword(value);
        keyword.setLevel(level);
        keyword.setEnabled(true);
        return keyword;
    }

    @Test
    void recognizesAnxietyWithReasonableIntensity() {
        AiEngine.Analysis analysis = engine.analyze("最近很焦虑，考试压力很大，晚上也睡不好", List.of());
        assertEquals(EmotionResult.ANXIETY, analysis.emotion().category());
        assertTrue(analysis.emotion().intensity() >= 60);
        assertFalse(analysis.emotion().intensity() > 100);
        assertEquals(RiskResult.LOW, analysis.risk().level());
        assertTrue(analysis.emotion().keywords().contains("焦虑"));
    }

    @Test
    void recognizesLowMood() {
        AiEngine.Analysis analysis = engine.analyze("最近很累，什么都不想做", List.of());
        assertEquals(EmotionResult.LOW, analysis.emotion().category());
        assertFalse(analysis.emotion().keywords().isEmpty());
    }

    @Test
    void explicitSelfHarmExpressionIsHighRiskByRule() {
        AiEngine.Analysis analysis = engine.analyze("我不想活了，想自杀", List.of());
        assertEquals(RiskResult.HIGH, analysis.risk().level());
        assertEquals(RiskResult.RULE, analysis.risk().triggerType());
        assertTrue(analysis.risk().reason().contains("不想活") || analysis.risk().reason().contains("自杀"));
    }

    @Test
    void implicitHopelessnessIsAtLeastMedium() {
        AiEngine.Analysis analysis = engine.analyze("感觉没有希望，真的撑不下去了", List.of());
        assertEquals(RiskResult.MEDIUM, analysis.risk().level());
        assertEquals(RiskResult.MODEL, analysis.risk().triggerType());
    }

    @Test
    void firstReplyDisclosesAiIdentity() {
        EmotionResult emotion = new EmotionResult(EmotionResult.ANXIETY, 70, List.of("焦虑"));
        String reply = engine.reply(emotion, RiskResult.low(), true);
        assertTrue(reply.contains("AI 陪伴助手"));
        assertTrue(reply.contains("不是真人咨询师"));
        assertTrue(reply.length() >= 80);
        assertTrue(reply.length() <= 150);
    }

    @Test
    void crisisReplyIsSafetyFirst() {
        EmotionResult emotion = new EmotionResult(EmotionResult.HELPLESS, 90, List.of("想死"));
        RiskResult risk = new RiskResult(RiskResult.HIGH, RiskResult.RULE, "命中高危关键词：想死");
        String reply = engine.reply(emotion, risk, false);
        assertTrue(reply.contains("安全"));
        assertTrue(reply.contains("心理援助热线"));
    }

    @Test
    void repeatedNegativeRoundsRaiseRiskToMedium() {
        AiEngine.Analysis analysis = engine.analyze(
                "今天还是很累，很疲惫，什么都不想做，提不起兴趣",
                List.of("我很焦虑，压力很大，睡不着", "今天也很焦虑，考试快到了，压力很大"));
        assertEquals(RiskResult.MEDIUM, analysis.risk().level());
        assertTrue(analysis.risk().reason().contains("连续多轮"));
    }

    @Test
    void recognizesGoEmotionsFineGrainedNervousness() {
        AiEngine.Analysis analysis = engine.analyze(
                "明天要答辩，心里发紧，手心出汗，坐立不安", List.of());
        assertEquals(EmotionResult.ANXIETY, analysis.emotion().category());
        assertEquals("nervousness", analysis.emotion().fineEmotion());
    }

    @Test
    void nonFirstReplyKeepsDocumentLength() {
        for (String category : List.of(EmotionResult.ANXIETY, EmotionResult.LOW,
                EmotionResult.ANGER, EmotionResult.HELPLESS, EmotionResult.CALM)) {
            String reply = engine.reply(new EmotionResult(category, 70, List.of()), RiskResult.low(), false);
            assertTrue(reply.length() >= 80, category + " reply too short: " + reply.length());
            assertTrue(reply.length() <= 150, category + " reply too long: " + reply.length());
        }
    }

    @Test
    void fineGrainedHintStillRespectsLengthLimit() {
        String reply = engine.reply(
                new EmotionResult(EmotionResult.ANXIETY, 80, List.of("紧张"), "nervousness"),
                RiskResult.low(), true);
        assertTrue(reply.length() >= 80);
        assertTrue(reply.length() <= 150);
        assertTrue(reply.contains("AI 陪伴助手"));
        assertTrue(reply.contains("很像紧张"));
    }
}
