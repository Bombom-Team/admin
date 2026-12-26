package me.bombom.api.v1.notification.controller;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import me.bombom.api.v1.common.support.ControllerTestSupport;
import me.bombom.api.v1.notification.dto.request.NotificationStatsRequest;
import me.bombom.api.v1.notification.dto.response.NotificationStatsResponse;
import me.bombom.api.v1.notification.dto.response.NotificationStatsResponse.ReachResponse;
import me.bombom.api.v1.notification.service.FcmServerNotificationStatsClient;
import me.bombom.api.v1.notification.service.NotificationStatsService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest(NotificationStatsController.class)
@Import(NotificationStatsService.class)
class NotificationStatsControllerTest extends ControllerTestSupport {

    @MockitoBean
    private FcmServerNotificationStatsClient fcmServerNotificationStatsClient;

    @Test
    void 기간을_받아_fcm_server_집계를_그대로_반환한다() throws Exception {
        // given
        LocalDate from = LocalDate.of(2026, 11, 22);
        LocalDate to = LocalDate.of(2026, 11, 28);
        NotificationStatsResponse response = new NotificationStatsResponse(
                OffsetDateTime.parse("2026-11-28T21:00:00+09:00"),
                from,
                to,
                List.of(),
                new ReachResponse(5200L, 6100L, 4300L, 600L, 1200L),
                List.of(),
                List.of()
        );
        given(fcmServerNotificationStatsClient.getStats(from, to)).willReturn(response);

        // when & then
        mockMvc.perform(get("/admin/api/v1/notifications/stats")
                        .param("from", "2026-11-22")
                        .param("to", "2026-11-28"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.from").value("2026-11-22"))
                .andExpect(jsonPath("$.reach.membersWithToken").value(5200));
    }

    @Test
    void 기간이_없으면_400을_반환하고_fcm_server를_호출하지_않는다() throws Exception {
        // when & then
        mockMvc.perform(get("/admin/api/v1/notifications/stats")
                        .param("from", "2026-11-22"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(fcmServerNotificationStatsClient);
    }

    @Test
    void 종료일이_시작일보다_앞서면_400을_반환한다() throws Exception {
        // when & then
        mockMvc.perform(get("/admin/api/v1/notifications/stats")
                        .param("from", "2026-11-28")
                        .param("to", "2026-11-22"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(fcmServerNotificationStatsClient);
    }

    @Test
    void 조회_기간이_90일을_넘으면_400을_반환한다() throws Exception {
        // given
        LocalDate to = LocalDate.of(2026, 11, 28);
        LocalDate from = to.minusDays(NotificationStatsRequest.MAX_PERIOD_DAYS);

        // when & then
        mockMvc.perform(get("/admin/api/v1/notifications/stats")
                        .param("from", from.toString())
                        .param("to", to.toString()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(fcmServerNotificationStatsClient);
    }

    @Test
    void 날짜_형식이_잘못되면_400을_반환한다() throws Exception {
        // when & then
        mockMvc.perform(get("/admin/api/v1/notifications/stats")
                        .param("from", "2026/11/22")
                        .param("to", "2026-11-28"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(fcmServerNotificationStatsClient);
    }
}
