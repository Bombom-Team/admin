package me.bombom.api.v1.permission.service;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.member.repository.MemberRepository;
import me.bombom.api.v1.permission.domain.AdminPermission;
import me.bombom.api.v1.permission.domain.AdminPermissionType;
import me.bombom.api.v1.permission.dto.response.AdminPermissionMemberResponse;
import me.bombom.api.v1.permission.repository.AdminPermissionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminPermissionService {

    private final AdminPermissionRepository adminPermissionRepository;
    private final MemberRepository memberRepository;

    public List<AdminPermissionType> getPermissions(Long memberId) {
        return adminPermissionRepository.findAllByMemberIdOrderByPermission(memberId)
                .stream()
                .map(AdminPermission::getPermission)
                .toList();
    }

    public List<AdminPermissionMemberResponse> getPermissionMembers(AdminPermissionType permission) {
        List<Long> memberIds = adminPermissionRepository.findAllByPermission(permission)
                .stream()
                .map(AdminPermission::getMemberId)
                .toList();
        if (memberIds.isEmpty()) {
            return List.of();
        }
        return memberRepository.findAllById(memberIds)
                .stream()
                .sorted(Comparator.comparing(Member::getId))
                .map(AdminPermissionMemberResponse::from)
                .toList();
    }

    public void validatePermission(Long memberId, AdminPermissionType permission) {
        if (adminPermissionRepository.existsByMemberIdAndPermission(memberId, permission)) {
            return;
        }
        throw accessDenied(memberId, permission);
    }

    @Transactional
    public void grantPermission(Member requester, AdminPermissionType permission, Long memberId) {
        List<AdminPermission> adminPermissions = adminPermissionRepository.findAllByPermissionForUpdate(permission);
        validateHolder(adminPermissions, requester.getId(), permission);
        if (findAdminPermission(adminPermissions, memberId).isPresent()) {
            return;
        }
        validateAdmin(memberId);
        adminPermissionRepository.save(AdminPermission.builder()
                .memberId(memberId)
                .permission(permission)
                .build());
    }

    @Transactional
    public void revokePermission(Member requester, AdminPermissionType permission, Long memberId) {
        List<AdminPermission> adminPermissions = adminPermissionRepository.findAllByPermissionForUpdate(permission);
        validateHolder(adminPermissions, requester.getId(), permission);
        validateNotSelf(requester, memberId, permission);
        Optional<AdminPermission> target = findAdminPermission(adminPermissions, memberId);
        if (target.isEmpty()) {
            return;
        }
        adminPermissionRepository.delete(target.get());
    }

    // 어드민 역할을 잃은 회원은 권한도 함께 잃는다
    @Transactional
    public void revokeAllPermissions(Long memberId) {
        adminPermissionRepository.deleteAllByMemberId(memberId);
    }

    private Optional<AdminPermission> findAdminPermission(List<AdminPermission> adminPermissions, Long memberId) {
        return adminPermissions.stream()
                .filter(adminPermission -> adminPermission.isGrantedTo(memberId))
                .findFirst();
    }

    private void validateHolder(List<AdminPermission> adminPermissions, Long memberId, AdminPermissionType permission) {
        if (findAdminPermission(adminPermissions, memberId).isPresent()) {
            return;
        }
        throw accessDenied(memberId, permission);
    }

    private void validateNotSelf(Member requester, Long memberId, AdminPermissionType permission) {
        if (requester.getId().equals(memberId)) {
            throw new CIllegalArgumentException(ErrorDetail.SELF_PERMISSION_REVOKE)
                    .addContext(ErrorContextKeys.OPERATION, "revokePermission")
                    .addContext("permission", permission);
        }
    }

    private void validateAdmin(Long memberId) {
        if (memberRepository.existsAdminById(memberId)) {
            return;
        }
        throw new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                .addContext(ErrorContextKeys.ENTITY_TYPE, "admin")
                .addContext(ErrorContextKeys.MEMBER_ID, memberId);
    }

    private CIllegalArgumentException accessDenied(Long memberId, AdminPermissionType permission) {
        return new CIllegalArgumentException(ErrorDetail.HANDLE_ACCESS_DENIED)
                .addContext(ErrorContextKeys.MEMBER_ID, memberId)
                .addContext("permission", permission);
    }
}
