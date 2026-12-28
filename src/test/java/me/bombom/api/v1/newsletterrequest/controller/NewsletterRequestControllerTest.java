package me.bombom.api.v1.newsletterrequest.controller;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import me.bombom.api.v1.common.support.ControllerTestSupport;
import me.bombom.api.v1.newsletterrequest.dto.response.ApproveNewsletterRequestResponse;
import me.bombom.api.v1.newsletterrequest.service.NewsletterRequestService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest(NewsletterRequestController.class)
class NewsletterRequestControllerTest extends ControllerTestSupport {

    @MockitoBean
    private NewsletterRequestService newsletterRequestService;

    @Test
    void 요청_본문_없이도_뉴스레터_신청을_승인할_수_있다() throws Exception {
        // given
        given(newsletterRequestService.approve(1L, null))
                .willReturn(new ApproveNewsletterRequestResponse(2L));

        // when & then
        mockMvc.perform(post("/admin/api/v1/newsletter-requests/1/approve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.newsletterId").value(2));
    }

    @Test
    void 지원하지_않는_발행_국가로_신청을_승인하면_거절한다() throws Exception {
        // given
        String body = """
                {"publicationCountry":"ZZ"}
                """;

        // when & then
        mockMvc.perform(post("/admin/api/v1/newsletter-requests/1/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest());
    }
}
