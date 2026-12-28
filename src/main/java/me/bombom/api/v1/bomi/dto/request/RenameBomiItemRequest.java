package me.bombom.api.v1.bomi.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import jakarta.validation.constraints.NotBlank;

public record RenameBomiItemRequest(

        @NotBlank
        @Schema(description = "새 아이템 이름. 앞뒤 공백을 뺀 1~50자", requiredMode = RequiredMode.REQUIRED)
        String name
) {
}
