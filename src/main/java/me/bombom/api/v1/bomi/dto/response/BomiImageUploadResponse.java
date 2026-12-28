package me.bombom.api.v1.bomi.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import java.util.List;

public record BomiImageUploadResponse(

        @Schema(description = "올린 이미지 URL(요청한 파일 순서). 아이템 추가 요청의 layers[].imageUrl로 쓴다", requiredMode = RequiredMode.REQUIRED)
        List<String> imageUrls
) {
}
