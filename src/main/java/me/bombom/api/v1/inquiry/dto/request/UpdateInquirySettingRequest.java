package me.bombom.api.v1.inquiry.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdateInquirySettingRequest(

        @NotNull
        @Min(value = 1, message = "노출 기간은 1개월 이상이어야 합니다.")
        Integer visibleMonths
) {
}
