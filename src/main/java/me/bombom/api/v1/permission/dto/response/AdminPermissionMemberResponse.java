package me.bombom.api.v1.permission.dto.response;

import me.bombom.api.v1.member.domain.Member;

public record AdminPermissionMemberResponse(
        Long memberId,
        String nickname,
        String email
) {

    public static AdminPermissionMemberResponse from(Member member) {
        return new AdminPermissionMemberResponse(member.getId(), member.getNickname(), member.getEmail());
    }
}
