package me.bombom.api.v1.bomi.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import me.bombom.api.v1.bomi.domain.BomiUnlockType;

public record SaveBomiUnlockConditionRequest(

        @NotNull
        @Schema(description = "해금 조건 종류. SECRET은 회원에게 조건을 공개하지 않고 자동으로 열리지 않는다",
                requiredMode = RequiredMode.REQUIRED)
        BomiUnlockType type,

        @NotNull
        @Min(value = 1, message = "threshold는 1 이상이어야 합니다.")
        @Schema(description = "기준값(회 또는 일). 1 이상", requiredMode = RequiredMode.REQUIRED)
        Integer threshold
) {
}
