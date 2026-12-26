package me.bombom.api.v1.notification.controller;

import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.notification.dto.request.NotificationStatsRequest;
import me.bombom.api.v1.notification.dto.response.NotificationStatsResponse;
import me.bombom.api.v1.notification.service.NotificationStatsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/api/v1/notifications")
public class NotificationStatsController implements NotificationStatsControllerApi {

    private final NotificationStatsService notificationStatsService;

    @Override
    @GetMapping("/stats")
    public NotificationStatsResponse getStats(@ModelAttribute NotificationStatsRequest request) {
        return notificationStatsService.getStats(request);
    }
}
