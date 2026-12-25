package com.aimindcare.ai;

import java.util.List;

/**
 * 情绪识别结果。category 保持文档要求的 5 类；
 * fineEmotion 为 GoEmotions 27 类标签体系中的细粒度标签（可为空），仅用于内部话术选择。
 */
public record EmotionResult(String category, int intensity, List<String> keywords, String fineEmotion) {
    public static final String ANXIETY = "焦虑";
    public static final String LOW = "低落";
    public static final String ANGER = "愤怒";
    public static final String HELPLESS = "无助";
    public static final String CALM = "平静";

    public EmotionResult(String category, int intensity, List<String> keywords) {
        this(category, intensity, keywords, null);
    }
}
