package me.bombom.api.v1.bomi.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

public record BomiItemBasicResponse(

        @Schema(description = "바뀐 기본 아이템 여부", requiredMode = RequiredMode.REQUIRED)
        boolean isBasic,

        @Schema(description = "특별로 바꾸면서 갈아입힌 회원 수. 기본으로 바꾸면 0", requiredMode = RequiredMode.REQUIRED)
        long redressedCount
) {
}
