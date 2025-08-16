package com.work.project.jobs;

import com.work.project.service.MonitorService;
import lombok.AllArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@AllArgsConstructor
public class MonitorScheduler {

    @Autowired
    private MonitorService monitorService;

    @Value("#{'${available.domains}'.split(',')}")
    private List<String> availableDomains;

    @Scheduled(cron = "0 0 0 */7 * *")  // every 7 days
    public void runEvery7Days() {
        this.monitorService.determinateCertificatesExpiry(availableDomains);
    }

    @Scheduled(cron = "0 0 0 1 * *")  // on the 1st of every month
    public void runEvery30Days() {
        this.monitorService.determinateCertificatesExpiry(availableDomains);
    }

    @Scheduled(cron = "0 0 0 1 1,4,7,10 *")  // quarterly on Jan, Apr, Jul, Oct
    public void runEvery90Days() {
        this.monitorService.determinateCertificatesExpiry(availableDomains);
    }
}
