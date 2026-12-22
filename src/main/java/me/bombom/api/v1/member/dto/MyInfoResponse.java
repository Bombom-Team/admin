package me.bombom.api.v1.member.dto;

import java.util.List;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.permission.domain.AdminPermissionType;

public record MyInfoResponse(
        Long id,
        String nickname,
        String email,
        List<AdminPermissionType> permissions
) {

    public static MyInfoResponse of(Member member, List<AdminPermissionType> permissions) {
        return new MyInfoResponse(member.getId(), member.getNickname(), member.getEmail(), permissions);
    }
}
