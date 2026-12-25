package com.aimindcare.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * GoEmotions 标签体系的中文轻量适配层。
 *
 * <p>GoEmotions（google-research/google-research/goemotions）提供 27 类细粒度情绪标签，
 * 但语料是英文 Reddit 评论，不能直接用于中文心理咨询对话的分类。这里只采用其标签体系，
 * 为每类标签维护一组中文线索词，并映射回文档要求的 5 个情绪类别。这样可以在不引入外部
 * 模型、不改变接口字段的前提下，让情绪命名和共情话术更具体。</p>
 *
 * <p>本类不复制 GoEmotions 数据集内容。若后续用该数据集训练模型，需另行遵守其数据条款，
 * 并补充中文咨询语料的标注与评估。</p>
 */
public final class GoEmotionsLexicon {

    public record Entry(String label, String displayName, List<String> parents, List<String> cues) {
    }

    private static final List<Entry> ENTRIES = List.of(
            // 负向：焦虑 / 无助
            new Entry("nervousness", "紧张", List.of(EmotionResult.ANXIETY),
                    List.of("焦虑", "紧张", "忐忑", "心慌", "坐立不安", "手心出汗", "发抖", "压力")),
            new Entry("fear", "害怕", List.of(EmotionResult.ANXIETY, EmotionResult.HELPLESS),
                    List.of("害怕", "恐惧", "发怵", "心惊", "恐慌", "怕")),
            new Entry("confusion", "困惑", List.of(EmotionResult.ANXIETY, EmotionResult.HELPLESS),
                    List.of("困惑", "想不通", "不明白", "混乱", "纠结", "不知道怎么办")),
            // 负向：低落
            new Entry("sadness", "难过", List.of(EmotionResult.LOW, EmotionResult.HELPLESS),
                    List.of("难过", "伤心", "低落", "想哭", "哭了", "失落", "郁闷", "空落落", "累", "疲惫")),
            new Entry("grief", "哀伤", List.of(EmotionResult.LOW, EmotionResult.HELPLESS),
                    List.of("失去", "去世", "离开", "哀伤", "悲痛", "想念")),
            new Entry("disappointment", "失望", List.of(EmotionResult.LOW, EmotionResult.HELPLESS),
                    List.of("失望", "落空", "没达到", "期待落空", "白费")),
            new Entry("remorse", "自责", List.of(EmotionResult.LOW, EmotionResult.HELPLESS),
                    List.of("后悔", "自责", "内疚", "对不起", "怪我")),
            new Entry("embarrassment", "尴尬", List.of(EmotionResult.LOW),
                    List.of("尴尬", "难堪", "丢脸", "不好意思", "社死")),
            // 负向：愤怒
            new Entry("anger", "愤怒", List.of(EmotionResult.ANGER),
                    List.of("生气", "愤怒", "火大", "气死", "恼火", "想骂")),
            new Entry("annoyance", "烦躁", List.of(EmotionResult.ANGER),
                    List.of("烦", "烦躁", "心烦", "厌烦", "被打扰", "受不了")),
            new Entry("disgust", "厌恶", List.of(EmotionResult.ANGER),
                    List.of("恶心", "厌恶", "反感", "鄙视")),
            new Entry("disapproval", "不认同", List.of(EmotionResult.ANGER),
                    List.of("不认同", "反对", "不应该", "不赞成", "看不惯")),
            // 正向 / 平稳
            new Entry("admiration", "钦佩", List.of(EmotionResult.CALM),
                    List.of("佩服", "敬佩", "崇拜")),
            new Entry("amusement", "好笑", List.of(EmotionResult.CALM),
                    List.of("好笑", "搞笑", "有趣", "哈哈")),
            new Entry("approval", "认可", List.of(EmotionResult.CALM),
                    List.of("赞同", "支持", "认可", "不错")),
            new Entry("caring", "关心", List.of(EmotionResult.CALM),
                    List.of("关心", "照顾", "心疼")),
            new Entry("curiosity", "好奇", List.of(EmotionResult.CALM),
                    List.of("好奇", "想知道", "想了解")),
            new Entry("desire", "渴望", List.of(EmotionResult.CALM),
                    List.of("想要", "渴望", "希望得到")),
            new Entry("excitement", "兴奋", List.of(EmotionResult.CALM),
                    List.of("兴奋", "激动", "期待")),
            new Entry("gratitude", "感激", List.of(EmotionResult.CALM),
                    List.of("感谢", "谢谢", "感激")),
            new Entry("joy", "喜悦", List.of(EmotionResult.CALM),
                    List.of("开心", "高兴", "快乐", "喜悦")),
            new Entry("love", "爱", List.of(EmotionResult.CALM),
                    List.of("爱", "喜欢", "在乎", "珍惜")),
            new Entry("optimism", "乐观", List.of(EmotionResult.CALM),
                    List.of("希望", "会好的", "乐观", "期待好转")),
            new Entry("pride", "自豪", List.of(EmotionResult.CALM),
                    List.of("自豪", "骄傲", "成就感")),
            new Entry("realization", "领悟", List.of(EmotionResult.CALM),
                    List.of("意识到", "原来", "想明白", "发现")),
            new Entry("relief", "释然", List.of(EmotionResult.CALM),
                    List.of("松了一口气", "释然", "放心了", "终于")),
            new Entry("surprise", "惊讶", List.of(EmotionResult.CALM),
                    List.of("惊讶", "没想到", "震惊", "意外"))
    );

    private static final Map<String, String> HINTS = new LinkedHashMap<>();

    static {
        HINTS.put("nervousness", "这种一直紧绷、担心坏事发生的感觉，很像紧张。");
        HINTS.put("fear", "害怕自己撑不住，是很真实的感受。");
        HINTS.put("confusion", "暂时想不清楚也没关系，我们可以一起慢慢理一理。");
        HINTS.put("sadness", "这种低落和难过，不是一句“想开点”就能过去的。");
        HINTS.put("grief", "失去带来的痛需要时间，也值得被认真对待。");
        HINTS.put("disappointment", "期待落空的感觉，确实很不好受。");
        HINTS.put("remorse", "自责会让人反复回放当时的选择，但这不代表全是你的错。");
        HINTS.put("embarrassment", "那种想找个地缝钻进去的尴尬，真的很折磨人。");
        HINTS.put("anger", "被这样对待，生气是有道理的。");
        HINTS.put("annoyance", "反复被打扰的烦躁，很消耗人。");
        HINTS.put("disgust", "那种反感是很直接的身体反应，不用勉强自己接受。");
        HINTS.put("disapproval", "你觉得这件事不对，这种不认同很清楚。");
        HINTS.put("admiration", "你欣赏的那个人身上，也许有你很看重的东西。");
        HINTS.put("amusement", "能笑出来一会儿，也是很好的喘息。");
        HINTS.put("approval", "你清楚自己认可什么，这很难得。");
        HINTS.put("caring", "你愿意为别人操心，也别忘了照顾自己。");
        HINTS.put("curiosity", "这份好奇，也许会带你看到新的可能。");
        HINTS.put("desire", "想要什么，本身就是了解自己的线索。");
        HINTS.put("excitement", "这份期待让身体都跟着动起来了。");
        HINTS.put("gratitude", "被人认真对待的感觉，很珍贵。");
        HINTS.put("joy", "这份开心值得被好好记住。");
        HINTS.put("love", "在乎一个人，也会让人变得很柔软。");
        HINTS.put("optimism", "你还能看到一点希望，这很重要。");
        HINTS.put("pride", "这份成就感，是你自己一步步挣来的。");
        HINTS.put("realization", "能意识到这一点，本身就是很重要的进展。");
        HINTS.put("relief", "终于松了一口气，这种感觉值得停留一会儿。");
        HINTS.put("surprise", "突然发生的事，确实会让人一时反应不过来。");
    }

    private GoEmotionsLexicon() {
    }

    /**
     * 在当前粗粒度类别下寻找最匹配的 GoEmotions 细标签；没有命中返回 null。
     */
    public static String detect(String text, String parentCategory) {
        if (text == null || text.isBlank() || parentCategory == null) {
            return null;
        }
        String bestLabel = null;
        int bestHits = 0;
        for (Entry entry : ENTRIES) {
            if (!entry.parents().contains(parentCategory)) {
                continue;
            }
            int hits = 0;
            for (String cue : entry.cues()) {
                if (text.contains(cue)) {
                    hits++;
                }
            }
            if (hits > bestHits) {
                bestHits = hits;
                bestLabel = entry.label();
            }
        }
        return bestHits > 0 ? bestLabel : null;
    }

    public static List<String> matchedCues(String text, String label) {
        List<String> result = new ArrayList<>();
        if (text == null || label == null) {
            return result;
        }
        for (Entry entry : ENTRIES) {
            if (!entry.label().equals(label)) {
                continue;
            }
            for (String cue : entry.cues()) {
                if (text.contains(cue) && !result.contains(cue)) {
                    result.add(cue);
                }
            }
        }
        return result;
    }

    public static String hint(String label) {
        return label == null ? null : HINTS.get(label);
    }
}
