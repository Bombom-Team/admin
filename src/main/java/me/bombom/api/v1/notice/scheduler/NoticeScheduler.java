package me.bombom.api.v1.notice.scheduler;

import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.notice.service.NoticeService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class NoticeScheduler {

    private static final String DAILY_CRON = "0 0 0 * * *";
    private static final String ASIA_SEOUL = "Asia/Seoul";
    private final NoticeService noticeService;

    @Scheduled(cron = DAILY_CRON, zone = ASIA_SEOUL)
    public void deleteExpiredPrivateNotices() {
        noticeService.deleteExpiredPrivateNotices();
    }
}
