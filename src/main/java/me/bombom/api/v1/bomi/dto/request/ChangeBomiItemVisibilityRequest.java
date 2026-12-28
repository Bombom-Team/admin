package me.bombom.api.v1.bomi.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import jakarta.validation.constraints.NotNull;

public record ChangeBomiItemVisibilityRequest(

        @NotNull
        @Schema(description = "공개 여부. false면 입고 있던 회원을 갈아입힌다", requiredMode = RequiredMode.REQUIRED)
        Boolean isVisible
) {
}
