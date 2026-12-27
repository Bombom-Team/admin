package me.bombom.api.v1.bomi.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import me.bombom.api.v1.bomi.domain.BomiMemberSort;

public record BomiMembersRequest(

        @Schema(description = "정렬 지표. JOINED_AT은 가입일 오래된 순, 나머지는 내림차순. 없으면 MEDAL_COUNT", nullable = true)
        BomiMemberSort sort,

        @Schema(description = "닉네임 부분 일치 검색", nullable = true)
        String name,

        @Schema(description = "보유 여부를 함께 볼 아이템 id. 없으면 owned는 null", nullable = true)
        Long itemId
) {

    public BomiMemberSort sortOrDefault() {
        if (sort == null) {
            return BomiMemberSort.MEDAL_COUNT;
        }
        return sort;
    }

    public String nameOrNull() {
        if (name == null || name.isBlank()) {
            return null;
        }
        return name.strip();
    }
}
