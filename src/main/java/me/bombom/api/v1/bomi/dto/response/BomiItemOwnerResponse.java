package me.bombom.api.v1.bomi.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.time.LocalDateTime;
import me.bombom.api.v1.bomi.repository.BomiItemOwnerView;

public record BomiItemOwnerResponse(

        @Schema(description = "회원 id", requiredMode = RequiredMode.REQUIRED)
        Long memberId,

        @Schema(description = "닉네임", requiredMode = RequiredMode.REQUIRED)
        String nickname,

        @Schema(description = "이메일", requiredMode = RequiredMode.REQUIRED)
        String email,

        @Schema(description = "부여한 시각", requiredMode = RequiredMode.REQUIRED)
        LocalDateTime grantedAt,

        @Schema(description = "지금 착용 중인지", requiredMode = RequiredMode.REQUIRED)
        boolean isEquipped
) {

    public static BomiItemOwnerResponse from(BomiItemOwnerView view) {
        return new BomiItemOwnerResponse(
                view.getMemberId(),
                view.getNickname(),
                view.getEmail(),
                view.getGrantedAt(),
                view.getIsEquipped()
        );
    }
}
