package com.aimindcare.service;

import com.aimindcare.entity.Appointment;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 预约状态机的纯规则部分，便于单元测试覆盖：
 * - 24 小时内取消计入次数；
 * - 30 天内累计三次迟到取消，限制预约 7 天；
 * - 连续两次爽约，限制预约 7 天。
 */
public final class AppointmentRules {
    private AppointmentRules() {
    }

    public static boolean isLateCancel(LocalDateTime slotStart, LocalDateTime cancelAt, int freeHours) {
        return slotStart != null && cancelAt != null && cancelAt.isAfter(slotStart.minusHours(freeHours));
    }

    public static LocalDateTime restrictionEndByLateCancels(List<Appointment> lateCancels,
                                                            int limit, int restrictionDays) {
        if (lateCancels == null || lateCancels.size() < limit) {
            return null;
        }
        // 列表按取消时间倒序，最近一次迟到取消触发 7 天限制
        Appointment trigger = lateCancels.get(0);
        if (trigger.getCancelledAt() == null) {
            return null;
        }
        return trigger.getCancelledAt().plusDays(restrictionDays);
    }

    public static LocalDateTime restrictionEndByNoShows(List<LocalDateTime> noShowSlotEnds,
                                                        int limit, int restrictionDays) {
        if (noShowSlotEnds == null || noShowSlotEnds.size() < limit) {
            return null;
        }
        // 列表按时间倒序，最近一次爽约触发 7 天限制
        LocalDateTime trigger = noShowSlotEnds.get(0);
        return trigger == null ? null : trigger.plusDays(restrictionDays);
    }

    public static boolean isRestricted(LocalDateTime restrictionEnd, LocalDateTime now) {
        return restrictionEnd != null && now.isBefore(restrictionEnd);
    }
}
