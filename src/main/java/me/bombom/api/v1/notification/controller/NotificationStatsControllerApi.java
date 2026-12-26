package me.bombom.api.v1.notification.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import me.bombom.api.v1.notification.dto.request.NotificationStatsRequest;
import me.bombom.api.v1.notification.dto.response.NotificationStatsResponse;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.ModelAttribute;

@Tag(name = "Notification", description = "알림 지표 API")
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "인증 실패 (로그인 필요)", content = @Content),
        @ApiResponse(responseCode = "403", description = "권한 없음", content = @Content)
})
public interface NotificationStatsControllerApi {

    @Operation(summary = "알림 지표 조회", description = """
            fcm-server의 알림 지표 집계를 그대로 전달합니다.
            기간은 서울 날짜 기준 from, to를 모두 포함하며 최대 90일입니다.
            열림률은 기간에 보낸 알림 중 열린 비율(발송일 기준)이고, 이벤트는 발송 시점 수신 동의 회원 수로 나눈 근사치입니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "400", description = "기간이 없거나 잘못됨", content = @Content),
            @ApiResponse(responseCode = "500", description = "fcm-server 연동 실패", content = @Content)
    })
    NotificationStatsResponse getStats(@ParameterObject @ModelAttribute NotificationStatsRequest request);
}
