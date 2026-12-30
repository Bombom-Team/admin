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
        @Min(value = 0, message = "threshold는 0 이상이어야 합니다.")
        @Schema(description = "기준값(회 또는 일). SECRET이 아니면 1 이상이고, SECRET은 무시하고 0으로 저장한다",
                requiredMode = RequiredMode.REQUIRED)
        Integer threshold
) {
}
