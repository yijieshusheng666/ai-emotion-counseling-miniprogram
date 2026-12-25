package com.aimindcare.scheduler;

import com.aimindcare.service.AppointmentService;
import com.aimindcare.service.RiskService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class MindCareScheduler {
    private static final Logger log = LoggerFactory.getLogger(MindCareScheduler.class);

    private final AppointmentService appointmentService;
    private final RiskService riskService;

    public MindCareScheduler(AppointmentService appointmentService, RiskService riskService) {
        this.appointmentService = appointmentService;
        this.riskService = riskService;
    }

    /** 每分钟执行：受理超时、预约提醒、爽约标记、高危事件升级。 */
    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void tick() {
        try {
            appointmentService.processTimeouts();
            appointmentService.sendReminders();
            appointmentService.markNoShows();
            riskService.escalateOverdue();
        } catch (Exception e) {
            log.warn("定时任务执行出现异常：{}", e.getMessage());
        }
    }
}
