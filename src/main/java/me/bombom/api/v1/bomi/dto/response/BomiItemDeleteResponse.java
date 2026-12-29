package me.bombom.api.v1.bomi.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

public record BomiItemDeleteResponse(

        @Schema(description = "삭제하면서 갈아입힌 회원 수", requiredMode = RequiredMode.REQUIRED)
        long redressedCount,

        @Schema(description = "함께 지운 보유 기록 수", requiredMode = RequiredMode.REQUIRED)
        long revokedOwnerCount
) {
}
