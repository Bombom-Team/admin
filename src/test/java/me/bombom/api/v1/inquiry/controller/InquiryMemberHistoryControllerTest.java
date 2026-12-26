package me.bombom.api.v1.inquiry.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import me.bombom.api.v1.common.support.ControllerTestSupport;
import me.bombom.api.v1.inquiry.domain.InquiryStatus;
import me.bombom.api.v1.inquiry.dto.response.HistoryArticleResponse;
import me.bombom.api.v1.inquiry.dto.response.HistoryInquiryResponse;
import me.bombom.api.v1.inquiry.dto.response.HistoryMemberResponse;
import me.bombom.api.v1.inquiry.dto.response.HistorySubscriptionResponse;
import me.bombom.api.v1.inquiry.dto.response.InquiryMemberHistoryResponse;
import me.bombom.api.v1.inquiry.service.InquiryMemberHistoryService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest(controllers = InquiryMemberHistoryController.class)
class InquiryMemberHistoryControllerTest extends ControllerTestSupport {

    @MockitoBean
    private InquiryMemberHistoryService inquiryMemberHistoryService;

    @Test
    void 문의_회원_이력을_조회한다() throws Exception {
        // given
        LocalDateTime time = LocalDateTime.of(2026, 12, 1, 9, 0);
        given(inquiryMemberHistoryService.getMemberHistory(1L)).willReturn(new InquiryMemberHistoryResponse(
                new HistoryMemberResponse(12L, "봄봄", "bom@bombom.news", "KAKAO", time),
                List.of(new HistorySubscriptionResponse(3L, "뉴닉", time)),
                List.of(new HistoryArticleResponse(991L, "뉴닉", "제목", time)),
                List.of(new HistoryInquiryResponse(40L, "뉴스레터", InquiryStatus.DONE, time))));

        // when & then
        mockMvc.perform(get("/admin/api/v1/inquiries/rooms/1/member-history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.member.memberId").value(12))
                .andExpect(jsonPath("$.member.provider").value("KAKAO"))
                .andExpect(jsonPath("$.subscriptions[0].newsletterName").value("뉴닉"))
                .andExpect(jsonPath("$.recentArticles[0].articleId").value(991))
                .andExpect(jsonPath("$.previousInquiries[0].categoryName").value("뉴스레터"))
                .andExpect(jsonPath("$.previousInquiries[0].status").value("DONE"));
    }

    @Test
    void 회원_정보가_없으면_member는_null이고_나머지는_빈_배열이다() throws Exception {
        // given
        given(inquiryMemberHistoryService.getMemberHistory(1L)).willReturn(InquiryMemberHistoryResponse.empty());

        // when & then
        mockMvc.perform(get("/admin/api/v1/inquiries/rooms/1/member-history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.member").isEmpty())
                .andExpect(jsonPath("$.subscriptions").isEmpty())
                .andExpect(jsonPath("$.recentArticles").isEmpty())
                .andExpect(jsonPath("$.previousInquiries").isEmpty());
    }
}
