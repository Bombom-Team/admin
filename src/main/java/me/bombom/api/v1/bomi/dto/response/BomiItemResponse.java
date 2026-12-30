package me.bombom.api.v1.bomi.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.util.Comparator;
import java.util.List;
import me.bombom.api.v1.bomi.domain.BomiImageRole;
import me.bombom.api.v1.bomi.domain.BomiItem;
import me.bombom.api.v1.bomi.domain.BomiItemImage;
import me.bombom.api.v1.bomi.domain.BomiItemUnlockCondition;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import me.bombom.api.v1.bomi.domain.BomiUnlockType;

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

        @Schema(description = "STANDING 포즈의 모든 레이어 이미지(BASE·BLINK, zIndex 오름차순)", requiredMode = RequiredMode.REQUIRED)
        List<Image> images,

        @Schema(description = "부여받은 회원 수. 기본 아이템은 0", requiredMode = RequiredMode.REQUIRED)
        long ownerCount,

        @Schema(description = "해금 조건. 없으면 null", requiredMode = RequiredMode.NOT_REQUIRED)
        UnlockCondition unlockCondition
) {

    public static BomiItemResponse of(
            BomiItem item,
            List<BomiItemImage> standingImages,
            long ownerCount,
            BomiItemUnlockCondition condition
    ) {
        List<BomiItemImage> sortedImages = standingImages.stream()
                .sorted(Comparator.comparingInt(BomiItemImage::getZIndex))
                .toList();
        List<String> previewImageUrls = sortedImages.stream()
                .filter(image -> image.getRole() == BomiImageRole.BASE)
                .map(BomiItemImage::getImageUrl)
                .toList();
        List<Image> images = sortedImages.stream()
                .map(Image::from)
                .toList();
        return new BomiItemResponse(
                item.getId(),
                item.getName(),
                item.getSlot(),
                item.isBasic(),
                item.isDefault(),
                item.isVisible(),
                item.getDisplayOrder(),
                previewImageUrls,
                images,
                ownerCount,
                condition == null ? null : UnlockCondition.from(condition)
        );
    }

    public record UnlockCondition(

            @Schema(description = "해금 조건 종류", requiredMode = RequiredMode.REQUIRED)
            BomiUnlockType type,

            @Schema(description = "기준값(회 또는 일)", requiredMode = RequiredMode.REQUIRED)
            int threshold
    ) {

        public static UnlockCondition from(BomiItemUnlockCondition condition) {
            return new UnlockCondition(condition.getType(), condition.getThreshold());
        }
    }

    public record Image(

            @Schema(description = "이미지 URL", requiredMode = RequiredMode.REQUIRED)
            String imageUrl,

            @Schema(description = "겹치는 순서. 클수록 위에 그린다", requiredMode = RequiredMode.REQUIRED)
            int zIndex,

            @Schema(description = "BASE는 항상 보이고, BLINK는 눈을 깜빡일 때만 보인다", requiredMode = RequiredMode.REQUIRED)
            BomiImageRole role
    ) {

        public static Image from(BomiItemImage image) {
            return new Image(image.getImageUrl(), image.getZIndex(), image.getRole());
        }
    }
}
