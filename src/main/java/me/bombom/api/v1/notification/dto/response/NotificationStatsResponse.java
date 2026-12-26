package me.bombom.api.v1.notification.dto.response;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * fcm-server 어드민 알림 지표 집계 응답을 그대로 전달한다.
 * 카테고리·상태 같은 열거값은 fcm-server가 정의하므로 문자열로 받는다.
 */
public record NotificationStatsResponse(
        OffsetDateTime aggregatedAt,
        LocalDate from,
        LocalDate to,
        List<CategoryStatsResponse> categories,
        ReachResponse reach,
        List<PlatformOpenCountResponse> opensByPlatform,
        List<DailyStatsResponse> daily
) {

    /**
     * statusCounts, deviceSends는 토픽 발송(TOPIC)이면 null이다.
     * openRate는 MEMBER면 openedOfSent ÷ SENT, TOPIC이면 openedOfSent ÷ estimatedRecipients(근사)이다.
     */
    public record CategoryStatsResponse(
            String category,
            String deliveryMode,
            Map<String, Long> statusCounts,
            List<FailureReasonResponse> failureReasons,
            DeviceSendsResponse deviceSends,
            OpensResponse opens,
            long openedOfSent,
            Double openRate,
            Long medianSecondsToOpen,
            long consentingMembers,
            Long estimatedRecipients
    ) {
    }

    public record FailureReasonResponse(
            String reason,
            long count
    ) {
    }

    public record DeviceSendsResponse(
            long success,
            long failure
    ) {
    }

    public record OpensResponse(
            long linked,
            long uniqueLinked,
            long unlinked
    ) {
    }

    public record ReachResponse(
            long membersWithToken,
            long devicesWithToken,
            long devicesOsPermissionGranted,
            long devicesOsPermissionDenied,
            long devicesOsPermissionUnknown
    ) {
    }

    public record PlatformOpenCountResponse(
            String platform,
            long count
    ) {
    }

    /**
     * 발송일 하루·카테고리 하나의 수치. sent는 토픽 발송이면 null, estimatedRecipients는 회원별 발송이면 null이다.
     */
    public record DailyStatsResponse(
            LocalDate date,
            String category,
            Long sent,
            long opened,
            Long estimatedRecipients
    ) {
    }
}
