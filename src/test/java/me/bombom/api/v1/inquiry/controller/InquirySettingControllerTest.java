package me.bombom.api.v1.inquiry.controller;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import me.bombom.api.v1.common.support.ControllerTestSupport;
import me.bombom.api.v1.inquiry.dto.response.InquirySettingResponse;
import me.bombom.api.v1.inquiry.service.InquirySettingService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest(controllers = InquirySettingController.class)
class InquirySettingControllerTest extends ControllerTestSupport {

    @MockitoBean
    private InquirySettingService inquirySettingService;

    @Test
    void 노출_기간_설정을_조회한다() throws Exception {
        // given
        given(inquirySettingService.getSetting()).willReturn(new InquirySettingResponse(6));

        // when & then
        mockMvc.perform(get("/admin/api/v1/inquiries/settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.visibleMonths").value(6));
    }

    @Test
    void 노출_기간을_변경한다() throws Exception {
        // when & then
        mockMvc.perform(patch("/admin/api/v1/inquiries/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"visibleMonths\": 12}"))
                .andExpect(status().isOk());
        verify(inquirySettingService).updateSetting(argThat(request -> request.visibleMonths() == 12));
    }

    @Test
    void 노출_기간이_1_미만이면_400을_반환한다() throws Exception {
        // when & then
        mockMvc.perform(patch("/admin/api/v1/inquiries/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"visibleMonths\": 0}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(inquirySettingService);
    }

    @Test
    void 노출_기간이_없으면_400을_반환한다() throws Exception {
        // when & then
        mockMvc.perform(patch("/admin/api/v1/inquiries/settings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(inquirySettingService);
    }
}
