package com.aimindcare.ai;

public record RiskResult(String level, String triggerType, String reason) {
    public static final String LOW = "LOW";
    public static final String MEDIUM = "MEDIUM";
    public static final String HIGH = "HIGH";

    public static final String RULE = "RULE";
    public static final String MODEL = "MODEL";

    public boolean isHigh() {
        return HIGH.equals(level);
    }

    public boolean isMedium() {
        return MEDIUM.equals(level);
    }

    public static RiskResult low() {
        return new RiskResult(LOW, RULE, "未命中风险规则");
    }
}
