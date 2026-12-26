package me.bombom.api.v1.inquiry.service;

import java.util.List;

public record InquiryRoomDeletedEvent(
        Long roomId,
        List<String> imageUrls
) {
}
