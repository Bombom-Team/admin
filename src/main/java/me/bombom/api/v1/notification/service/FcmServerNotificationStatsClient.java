package me.bombom.api.v1.notification.service;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import me.bombom.api.v1.common.exception.CServerErrorException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.notification.dto.response.NotificationStatsResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * fcm-server의 어드민 알림 지표 집계 API를 호출한다.
 * 키는 서버 사이에서만 쓰고 브라우저에는 내보내지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FcmServerNotificationStatsClient {

    private static final String STATS_PATH = "/notifications/admin/stats";
    private static final String ADMIN_API_KEY_HEADER = "X-Admin-Api-Key";
    private static final String OPERATION = "fcmServerNotificationStats";

    private final WebClient.Builder webClientBuilder;

    @Value("${fcm-server.base-url:}")
    private String fcmServerBaseUrl;

    @Value("${FCM_ADMIN_API_KEY:}")
    private String adminApiKey;

    public NotificationStatsResponse getStats(LocalDate from, LocalDate to) {
        try {
            return createClient()
                    .get()
                    .uri(uriBuilder -> uriBuilder.path(STATS_PATH)
                            .queryParam("from", from)
                            .queryParam("to", to)
                            .build())
                    .retrieve()
                    .bodyToMono(NotificationStatsResponse.class)
                    .block();
        } catch (WebClientResponseException e) {
            log.error(
                    "fcm-server 알림 지표 API가 실패 응답을 반환했습니다. url: {}, status: {}, body: {}",
                    fcmServerBaseUrl + STATS_PATH,
                    e.getStatusCode().value(),
                    e.getResponseBodyAsString(),
                    e
            );
            throw new CServerErrorException(ErrorDetail.EXTERNAL_API_ERROR)
                    .addContext(ErrorContextKeys.OPERATION, OPERATION)
                    .addContext("status", e.getStatusCode().value());
        } catch (WebClientRequestException e) {
            log.error(
                    "fcm-server 알림 지표 API 요청에 실패했습니다. DNS, SG, 네트워크 연결 상태를 확인해주세요. url: {}, exceptionType: {}",
                    fcmServerBaseUrl + STATS_PATH,
                    e.getClass().getSimpleName(),
                    e
            );
            throw new CServerErrorException(ErrorDetail.EXTERNAL_API_ERROR)
                    .addContext(ErrorContextKeys.OPERATION, OPERATION)
                    .addContext("exceptionType", e.getClass().getSimpleName());
        }
    }

    private WebClient createClient() {
        return webClientBuilder
                .baseUrl(fcmServerBaseUrl)
                .defaultHeader(ADMIN_API_KEY_HEADER, adminApiKey)
                .build();
    }
}
