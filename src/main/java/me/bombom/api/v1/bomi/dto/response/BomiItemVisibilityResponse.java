package me.bombom.api.v1.bomi.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

public record BomiItemVisibilityResponse(

        @Schema(description = "바뀐 공개 여부", requiredMode = RequiredMode.REQUIRED)
        boolean isVisible,

        @Schema(description = "비공개로 바꾸면서 갈아입힌 회원 수. 공개로 바꾸면 0", requiredMode = RequiredMode.REQUIRED)
        long redressedCount
) {
}
