package me.bombom.api.v1.bomi.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import me.bombom.api.v1.bomi.domain.BomiSlot;

public record BomiItemOrderRequest(

        @NotNull
        @Schema(description = "순서를 바꿀 슬롯. BODY는 불가", requiredMode = RequiredMode.REQUIRED)
        BomiSlot slot,

        @NotEmpty
        @Schema(description = "슬롯의 모든 아이템 id(비공개 포함)를 보일 순서대로", requiredMode = RequiredMode.REQUIRED)
        List<@NotNull Long> itemIds
) {
}
