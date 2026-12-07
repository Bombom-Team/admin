package me.bombom.api.v1.notification.service;

import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.notification.dto.request.NotificationStatsRequest;
import me.bombom.api.v1.notification.dto.response.NotificationStatsResponse;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class NotificationStatsService {

    private final FcmServerNotificationStatsClient fcmServerNotificationStatsClient;

    public NotificationStatsResponse getStats(NotificationStatsRequest request) {
        request.validatePeriod();
        return fcmServerNotificationStatsClient.getStats(request.from(), request.to());
    }
}
