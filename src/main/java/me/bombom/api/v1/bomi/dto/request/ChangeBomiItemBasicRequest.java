package me.bombom.api.v1.bomi.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import jakarta.validation.constraints.NotNull;

public record ChangeBomiItemBasicRequest(

        @NotNull
        @Schema(description = "모든 회원이 가진 기본 아이템인지. false(특별)로 바꾸면 보유하지 않고 입고 있던 회원을 갈아입힌다",
                requiredMode = RequiredMode.REQUIRED)
        Boolean isBasic
) {
}
