package me.bombom.api.v1.inquiry.dto.request;

import jakarta.validation.constraints.NotNull;

public record AssignInquiryRoomRequest(

        @NotNull
        Long assigneeId,

        // 화면에 표시된 현재 담당자(없으면 null). DB의 담당자와 다르면 409
        Long currentAssigneeId
) {
}
