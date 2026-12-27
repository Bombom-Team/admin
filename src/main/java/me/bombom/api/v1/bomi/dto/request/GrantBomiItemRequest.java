package me.bombom.api.v1.bomi.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;

public record GrantBomiItemRequest(

        @NotEmpty
        @Size(max = 100, message = "한 번에 100명까지 부여할 수 있습니다.")
        @Schema(description = "부여할 회원 id 목록(1~100명). 이미 가진 회원은 건너뛴다", requiredMode = RequiredMode.REQUIRED)
        List<@NotNull @Positive Long> memberIds
) {
}
