package me.bombom.api.v1.inquiry.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import me.bombom.api.v1.common.config.QuerydslConfig;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.inquiry.domain.InquirySetting;
import me.bombom.api.v1.inquiry.dto.request.UpdateInquirySettingRequest;
import me.bombom.api.v1.inquiry.dto.response.InquirySettingResponse;
import me.bombom.api.v1.inquiry.repository.InquirySettingRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import({ InquirySettingService.class, QuerydslConfig.class })
class InquirySettingServiceTest {

    @Autowired
    private InquirySettingService inquirySettingService;

    @Autowired
    private InquirySettingRepository inquirySettingRepository;

    @Test
    void 노출_기간_설정을_조회한다() {
        // given
        inquirySettingRepository.save(InquirySetting.builder().visibleMonths(6).build());

        // when
        InquirySettingResponse response = inquirySettingService.getSetting();

        // then
        assertThat(response.visibleMonths()).isEqualTo(6);
    }

    @Test
    void 설정_행이_여러_개면_id가_가장_작은_행을_기준으로_한다() {
        // given
        InquirySetting first = inquirySettingRepository.save(InquirySetting.builder().visibleMonths(6).build());
        InquirySetting second = inquirySettingRepository.save(InquirySetting.builder().visibleMonths(12).build());

        // when
        inquirySettingService.updateSetting(new UpdateInquirySettingRequest(3));

        // then
        assertThat(inquirySettingService.getSetting().visibleMonths()).isEqualTo(3);
        assertThat(inquirySettingRepository.findById(first.getId()).orElseThrow().getVisibleMonths()).isEqualTo(3);
        assertThat(inquirySettingRepository.findById(second.getId()).orElseThrow().getVisibleMonths()).isEqualTo(12);
    }

    @Test
    void 노출_기간을_변경해도_새_행을_만들지_않는다() {
        // given
        inquirySettingRepository.save(InquirySetting.builder().visibleMonths(6).build());

        // when
        inquirySettingService.updateSetting(new UpdateInquirySettingRequest(12));

        // then
        assertThat(inquirySettingRepository.findAll())
                .singleElement()
                .extracting(InquirySetting::getVisibleMonths)
                .isEqualTo(12);
    }

    @Test
    void 설정_행이_없으면_조회_시_404_예외가_발생한다() {
        // when & then
        assertThatThrownBy(() -> inquirySettingService.getSetting())
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.ENTITY_NOT_FOUND);
    }

    @Test
    void 설정_행이_없으면_변경_시_새로_만들지_않고_404_예외가_발생한다() {
        // when & then
        assertThatThrownBy(() -> inquirySettingService.updateSetting(new UpdateInquirySettingRequest(6)))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.ENTITY_NOT_FOUND);
        assertThat(inquirySettingRepository.count()).isZero();
    }
}
