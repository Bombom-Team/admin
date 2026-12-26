package me.bombom.api.v1.inquiry.dto.request;

import java.util.List;
import me.bombom.api.v1.inquiry.domain.InquiryStatus;

public record GetInquiryRoomsRequest(

        List<InquiryStatus> statuses,
        Long assigneeId,
        Long categoryId
) {
}
