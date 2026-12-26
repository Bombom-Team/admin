package me.bombom.api.v1.permission.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import java.util.List;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.permission.domain.AdminPermissionType;
import me.bombom.api.v1.permission.dto.response.AdminPermissionMemberResponse;
import org.springframework.web.bind.annotation.PathVariable;

@Tag(name = "AdminPermissionType", description = "어드민 권한 관리 API")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "존재하지 않는 권한 코드", content = @Content),
        @ApiResponse(responseCode = "401", description = "인증 실패 (로그인 필요)", content = @Content),
        @ApiResponse(responseCode = "403", description = "권한 없음", content = @Content)
})
public interface AdminPermissionControllerApi {

    @Operation(summary = "권한 보유자 목록 조회", description = "해당 권한을 가진 어드민 목록을 조회합니다. 모든 어드민이 조회할 수 있습니다.")
    @ApiResponses({ @ApiResponse(responseCode = "200", description = "조회 성공") })
    List<AdminPermissionMemberResponse> getPermissionMembers(
            @Parameter(description = "권한 코드", example = "INQUIRY_SUPER_PERMISSION") @PathVariable AdminPermissionType permission);

    @Operation(summary = "권한 부여", description = "해당 권한을 가진 어드민만 다른 어드민에게 권한을 부여할 수 있습니다. 이미 가진 경우에도 성공합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "부여 성공"),
            @ApiResponse(responseCode = "403", description = "요청한 어드민이 해당 권한을 가지고 있지 않음", content = @Content),
            @ApiResponse(responseCode = "404", description = "존재하지 않는 회원이거나 어드민(role_id=2)이 아님", content = @Content)
    })
    void grantPermission(
            @Parameter(hidden = true) Member admin,
            @Parameter(description = "권한 코드", example = "INQUIRY_SUPER_PERMISSION") @PathVariable AdminPermissionType permission,
            @Parameter(description = "권한을 받을 어드민의 회원 ID") @PathVariable @Positive Long memberId);

    @Operation(summary = "권한 회수", description = "해당 권한을 가진 어드민만 회수할 수 있고, 자기 자신의 권한은 회수할 수 없습니다. 대상이 권한을 가지고 있지 않으면 아무 일도 하지 않고 성공합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "회수 성공"),
            @ApiResponse(responseCode = "400", description = "자기 자신의 권한을 회수하려고 함", content = @Content),
            @ApiResponse(responseCode = "403", description = "요청한 어드민이 해당 권한을 가지고 있지 않음", content = @Content)
    })
    void revokePermission(
            @Parameter(hidden = true) Member admin,
            @Parameter(description = "권한 코드", example = "INQUIRY_SUPER_PERMISSION") @PathVariable AdminPermissionType permission,
            @Parameter(description = "권한을 회수할 어드민의 회원 ID") @PathVariable @Positive Long memberId);
}
