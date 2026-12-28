package me.bombom.api.v1.bomi.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import me.bombom.api.v1.bomi.domain.BomiImageRole;
import me.bombom.api.v1.bomi.domain.BomiSlot;

public record CreateBomiItemRequest(

        @NotBlank
        @Schema(description = "아이템 이름. 앞뒤 공백을 뺀 1~50자", requiredMode = RequiredMode.REQUIRED)
        String name,

        @NotNull
        @Schema(description = "착용 슬롯. BODY는 추가할 수 없다", requiredMode = RequiredMode.REQUIRED)
        BomiSlot slot,

        @NotNull
        @Schema(
                description = "모든 회원이 가진 기본 아이템인지. false(특별 아이템)는 HEAD·NECK·BACK 슬롯만 가능하다",
                requiredMode = RequiredMode.REQUIRED
        )
        Boolean isBasic,

        @NotEmpty
        @Size(max = 4, message = "레이어는 4개까지 올릴 수 있습니다.")
        @Schema(description = "레이어 목록(1~4개). 이미지는 이미지 업로드 API로 먼저 올린 URL이다", requiredMode = RequiredMode.REQUIRED)
        List<@NotNull @Valid Layer> layers
) {

    public record Layer(

            @NotBlank
            @Schema(
                    description = "이미지 업로드 API가 준 URL(https://{bomi 버킷}.s3.{region}.amazonaws.com/items/...). 레이어끼리 겹칠 수 없다",
                    requiredMode = RequiredMode.REQUIRED
            )
            String imageUrl,

            @NotNull
            @Schema(description = "겹치는 순서. 클수록 위에 그린다. 한 아이템 안에서 겹칠 수 없다", requiredMode = RequiredMode.REQUIRED)
            Integer zIndex,

            @NotNull
            @Schema(description = "BASE는 항상 보이고, BLINK(FACE 전용)는 눈을 깜빡일 때만 보인다", requiredMode = RequiredMode.REQUIRED)
            BomiImageRole role
    ) {
    }
}
