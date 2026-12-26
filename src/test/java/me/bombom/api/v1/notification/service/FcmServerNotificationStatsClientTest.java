package me.bombom.api.v1.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import me.bombom.api.v1.common.exception.CServerErrorException;
import me.bombom.api.v1.notification.dto.response.NotificationStatsResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

/**
 * fcm-server를 호출하지 않고 WebClient 응답을 대역으로 바꿔 요청 형식과 응답 파싱만 검증한다.
 */
class FcmServerNotificationStatsClientTest {

    private static final String BASE_URL = "https://fcm.example.com/api/v1";
    private static final String API_KEY = "test-admin-key";
    private static final LocalDate FROM = LocalDate.of(2026, 11, 22);
    private static final LocalDate TO = LocalDate.of(2026, 11, 28);

    private final List<ClientRequest> requests = new ArrayList<>();

    @Test
    void 어드민_키를_헤더에_담아_기간별_집계를_요청하고_응답을_변환한다() {
        // given
        String body = """
                {
                  "aggregatedAt": "2026-11-28T21:00:00+09:00",
                  "from": "2026-11-22",
                  "to": "2026-11-28",
                  "categories": [{
                    "category": "ARTICLE",
                    "deliveryMode": "MEMBER",
                    "statusCounts": {"SENT": 1200, "DEAD": 9},
                    "failureReasons": [{"reason": "UNREGISTERED", "count": 5}],
                    "deviceSends": {"success": 1530, "failure": 22},
                    "opens": {"linked": 210, "uniqueLinked": 180, "unlinked": 14},
                    "openedOfSent": 180,
                    "openRate": 0.15,
                    "medianSecondsToOpen": 540,
                    "consentingMembers": 4100,
                    "estimatedRecipients": null
                  }],
                  "reach": {
                    "membersWithToken": 5200,
                    "devicesWithToken": 6100,
                    "devicesOsPermissionGranted": 4300,
                    "devicesOsPermissionDenied": 600,
                    "devicesOsPermissionUnknown": 1200
                  },
                  "opensByPlatform": [{"platform": "IOS", "count": 160}],
                  "daily": [{"date": "2026-11-22", "category": "EVENT", "sent": null, "opened": 7, "estimatedRecipients": 3900}]
                }
                """;
        FcmServerNotificationStatsClient client = createClient(HttpStatus.OK, body);

        // when
        NotificationStatsResponse response = client.getStats(FROM, TO);

        // then
        ClientRequest request = requests.getFirst();
        assertSoftly(softly -> {
            softly.assertThat(request.url().toString())
                    .isEqualTo(BASE_URL + "/notifications/admin/stats?from=2026-11-22&to=2026-11-28");
            softly.assertThat(request.headers().getFirst("X-Admin-Api-Key")).isEqualTo(API_KEY);
            softly.assertThat(response.categories().getFirst().openRate()).isEqualTo(0.15);
            softly.assertThat(response.categories().getFirst().statusCounts()).containsEntry("SENT", 1200L);
            softly.assertThat(response.reach().membersWithToken()).isEqualTo(5200L);
            softly.assertThat(response.daily().getFirst().sent()).isNull();
            softly.assertThat(response.daily().getFirst().estimatedRecipients()).isEqualTo(3900L);
        });
    }

    @Test
    void fcm_server가_실패_응답을_주면_외부_연동_예외로_바꾼다() {
        // given
        FcmServerNotificationStatsClient client = createClient(HttpStatus.UNAUTHORIZED, "");

        // when & then
        assertThatThrownBy(() -> client.getStats(FROM, TO))
                .isInstanceOf(CServerErrorException.class);
        assertThat(requests).hasSize(1);
    }

    private FcmServerNotificationStatsClient createClient(HttpStatus status, String body) {
        WebClient.Builder builder = WebClient.builder()
                .exchangeFunction(request -> {
                    requests.add(request);
                    return Mono.just(ClientResponse.create(status)
                            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                            .body(body)
                            .build());
                });
        FcmServerNotificationStatsClient client = new FcmServerNotificationStatsClient(builder);
        ReflectionTestUtils.setField(client, "fcmServerBaseUrl", BASE_URL);
        ReflectionTestUtils.setField(client, "adminApiKey", API_KEY);
        return client;
    }
}
