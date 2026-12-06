package me.bombom.api.v1.member.dto;

import me.bombom.api.v1.member.domain.Member;

public record MyInfoResponse(
        Long id,
        String nickname,
        String email
) {

    public static MyInfoResponse from(Member member) {
        return new MyInfoResponse(member.getId(), member.getNickname(), member.getEmail());
    }
}
