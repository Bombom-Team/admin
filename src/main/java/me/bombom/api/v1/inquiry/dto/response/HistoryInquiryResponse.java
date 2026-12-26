package me.bombom.api.v1.inquiry.dto.response;

import java.time.LocalDateTime;
import me.bombom.api.v1.inquiry.domain.InquiryRoom;
import me.bombom.api.v1.inquiry.domain.InquiryStatus;

public record HistoryInquiryResponse(
        Long roomId,
        String categoryName,
        InquiryStatus status,
        LocalDateTime createdAt
) {

    public static HistoryInquiryResponse of(InquiryRoom room, String categoryName) {
        return new HistoryInquiryResponse(room.getId(), categoryName, room.getStatus(), room.getCreatedAt());
    }
}
