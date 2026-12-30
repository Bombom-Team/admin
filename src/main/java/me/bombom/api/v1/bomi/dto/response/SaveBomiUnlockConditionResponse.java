package me.bombom.api.v1.bomi.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

public record SaveBomiUnlockConditionResponse(

        @Schema(description = "조건을 이미 달성해 이번에 새로 지급한 회원 수. 비공개 아이템이거나 다시 실행해 새로 받은 회원이 없으면 0",
                requiredMode = RequiredMode.REQUIRED)
        int grantedCount
) {
}
