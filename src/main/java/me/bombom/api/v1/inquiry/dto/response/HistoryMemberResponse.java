package me.bombom.api.v1.inquiry.dto.response;

import java.time.LocalDateTime;
import me.bombom.api.v1.member.domain.Member;

public record HistoryMemberResponse(
        Long memberId,
        String nickname,
        String email,
        String provider,
        LocalDateTime createdAt
) {

    public static HistoryMemberResponse from(Member member) {
        return new HistoryMemberResponse(
                member.getId(),
                member.getNickname(),
                member.getEmail(),
                member.getProvider(),
                member.getCreatedAt());
    }
}
