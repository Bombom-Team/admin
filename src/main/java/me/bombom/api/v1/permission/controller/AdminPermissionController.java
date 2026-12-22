package me.bombom.api.v1.permission.controller;

import jakarta.validation.constraints.Positive;
import java.util.List;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.common.resolver.LoginMember;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.permission.domain.AdminPermissionType;
import me.bombom.api.v1.permission.dto.response.AdminPermissionMemberResponse;
import me.bombom.api.v1.permission.service.AdminPermissionService;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/api/v1/permissions")
public class AdminPermissionController implements AdminPermissionControllerApi {

    private final AdminPermissionService adminPermissionService;

    @Override
    @GetMapping("/{permission}/members")
    public List<AdminPermissionMemberResponse> getPermissionMembers(@PathVariable AdminPermissionType permission) {
        return adminPermissionService.getPermissionMembers(permission);
    }

    @Override
    @PutMapping("/{permission}/members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void grantPermission(
            @LoginMember Member admin,
            @PathVariable AdminPermissionType permission,
            @PathVariable @Positive Long memberId) {
        adminPermissionService.grantPermission(admin, permission, memberId);
    }

    @Override
    @DeleteMapping("/{permission}/members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokePermission(
            @LoginMember Member admin,
            @PathVariable AdminPermissionType permission,
            @PathVariable @Positive Long memberId) {
        adminPermissionService.revokePermission(admin, permission, memberId);
    }
}
