package me.bombom.api.v1.bomi.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.time.LocalDateTime;
import me.bombom.api.v1.bomi.repository.BomiMemberMetricView;

public record BomiMemberMetricResponse(

        @Schema(description = "회원 id", requiredMode = RequiredMode.REQUIRED)
        Long memberId,

        @Schema(description = "닉네임", requiredMode = RequiredMode.REQUIRED)
        String nickname,

        @Schema(description = "이메일", requiredMode = RequiredMode.REQUIRED)
        String email,

        @Schema(description = "가입일시", requiredMode = RequiredMode.REQUIRED)
        LocalDateTime joinedAt,

        @Schema(description = "월간 랭킹 메달(금·은·동) 수", requiredMode = RequiredMode.REQUIRED)
        long medalCount,

        @Schema(description = "금메달 수", requiredMode = RequiredMode.REQUIRED)
        long goldMedalCount,

        @Schema(description = "은메달 수", requiredMode = RequiredMode.REQUIRED)
        long silverMedalCount,

        @Schema(description = "동메달 수", requiredMode = RequiredMode.REQUIRED)
        long bronzeMedalCount,

        @Schema(description = "받은 연속읽기 배지 중 최고 단계(7·15·30·50·100…500). 없으면 0", requiredMode = RequiredMode.REQUIRED)
        int bestStreakDays,

        @Schema(description = "올해 읽은 수", requiredMode = RequiredMode.REQUIRED)
        long yearlyReadCount,

        @Schema(description = "itemId 아이템을 보유했는지. itemId가 없으면 null", nullable = true)
        Boolean owned
) {

    public static BomiMemberMetricResponse of(BomiMemberMetricView view, boolean includesOwned) {
        return new BomiMemberMetricResponse(
                view.getMemberId(),
                view.getNickname(),
                view.getEmail(),
                view.getJoinedAt(),
                view.getMedalCount(),
                view.getGoldMedalCount(),
                view.getSilverMedalCount(),
                view.getBronzeMedalCount(),
                view.getBestStreakDays(),
                view.getYearlyReadCount(),
                ownedOf(view, includesOwned)
        );
    }

    private static Boolean ownedOf(BomiMemberMetricView view, boolean includesOwned) {
        if (includesOwned) {
            return view.getOwnedFlag() == 1;
        }
        return null;
    }
}
