package me.bombom.api.v1.inquiry.dto.response;

import me.bombom.api.v1.inquiry.domain.InquirySetting;

public record InquirySettingResponse(
        Integer visibleMonths
) {

    public static InquirySettingResponse from(InquirySetting setting) {
        return new InquirySettingResponse(setting.getVisibleMonths());
    }
}
