package me.bombom.api.v1.inquiry.service;

import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.inquiry.domain.InquirySetting;
import me.bombom.api.v1.inquiry.dto.request.UpdateInquirySettingRequest;
import me.bombom.api.v1.inquiry.dto.response.InquirySettingResponse;
import me.bombom.api.v1.inquiry.repository.InquirySettingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InquirySettingService {

    private final InquirySettingRepository inquirySettingRepository;

    public InquirySettingResponse getSetting() {
        return InquirySettingResponse.from(findSetting());
    }

    // 설정 행은 마이그레이션이 만든 한 행만 수정한다. 없으면 새로 만들지 않는다
    @Transactional
    public void updateSetting(UpdateInquirySettingRequest request) {
        findSetting().updateVisibleMonths(request.visibleMonths());
    }

    private InquirySetting findSetting() {
        return inquirySettingRepository.findTopByOrderById()
                .orElseThrow(() -> new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                        .addContext(ErrorContextKeys.ENTITY_TYPE, "inquirySetting"));
    }
}
