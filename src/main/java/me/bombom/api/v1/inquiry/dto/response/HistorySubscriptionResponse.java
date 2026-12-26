package me.bombom.api.v1.inquiry.dto.response;

import java.time.LocalDateTime;
import me.bombom.api.v1.subscribe.domain.Subscribe;

public record HistorySubscriptionResponse(
        Long newsletterId,
        String newsletterName,
        LocalDateTime subscribedAt
) {

    public static HistorySubscriptionResponse of(Subscribe subscribe, String newsletterName) {
        return new HistorySubscriptionResponse(subscribe.getNewsletterId(), newsletterName, subscribe.getCreatedAt());
    }
}
