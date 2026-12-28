package me.bombom.api.v1.bomi.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

public record BomiItemWearerCountResponse(

        @Schema(description = "이 아이템을 입고 있는 회원 수", requiredMode = RequiredMode.REQUIRED)
        long wearerCount
) {
}
