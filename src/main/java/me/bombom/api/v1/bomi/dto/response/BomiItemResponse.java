package me.bombom.api.v1.bomi.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.util.List;
import me.bombom.api.v1.bomi.domain.BomiItem;
import me.bombom.api.v1.bomi.domain.BomiSlot;

public record BomiItemResponse(

        @Schema(description = "아이템 id", requiredMode = RequiredMode.REQUIRED)
        Long id,

        @Schema(description = "아이템 이름", requiredMode = RequiredMode.REQUIRED)
        String name,

        @Schema(description = "착용 슬롯", requiredMode = RequiredMode.REQUIRED)
        BomiSlot slot,

        @Schema(description = "모든 회원이 가진 기본 아이템인지. 기본 아이템은 부여·회수할 수 없다", requiredMode = RequiredMode.REQUIRED)
        boolean isBasic,

        @Schema(description = "꾸민 적 없는 회원에게 보여 주는 아이템인지", requiredMode = RequiredMode.REQUIRED)
        boolean isDefault,

        @Schema(description = "회원 꾸미기 목록에 보이는지. 비공개 아이템은 새로 입을 수 없다", requiredMode = RequiredMode.REQUIRED)
        boolean isVisible,

        @Schema(description = "같은 슬롯 안에서 보이는 순서(1부터)", requiredMode = RequiredMode.REQUIRED)
        int displayOrder,

        @Schema(description = "STANDING 포즈의 기본 레이어 이미지(겹치는 순서)", requiredMode = RequiredMode.REQUIRED)
        List<String> previewImageUrls,

        @Schema(description = "부여받은 회원 수. 기본 아이템은 0", requiredMode = RequiredMode.REQUIRED)
        long ownerCount
) {

    public static BomiItemResponse of(BomiItem item, List<String> previewImageUrls, long ownerCount) {
        return new BomiItemResponse(
                item.getId(),
                item.getName(),
                item.getSlot(),
                item.isBasic(),
                item.isDefault(),
                item.isVisible(),
                item.getDisplayOrder(),
                previewImageUrls,
                ownerCount
        );
    }
}
