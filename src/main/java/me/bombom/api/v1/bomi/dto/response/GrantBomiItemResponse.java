package me.bombom.api.v1.bomi.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

public record GrantBomiItemResponse(

        @Schema(description = "새로 부여한 회원 수", requiredMode = RequiredMode.REQUIRED)
        int grantedCount,

        @Schema(description = "이미 가지고 있어 건너뛴 회원 수", requiredMode = RequiredMode.REQUIRED)
        int skippedCount
) {
}
