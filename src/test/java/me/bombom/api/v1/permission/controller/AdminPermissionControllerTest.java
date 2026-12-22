package me.bombom.api.v1.permission.controller;

import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import me.bombom.api.v1.common.support.ControllerTestSupport;
import me.bombom.api.v1.common.support.LoginAdminTestConfig;
import me.bombom.api.v1.permission.domain.AdminPermissionType;
import me.bombom.api.v1.permission.dto.response.AdminPermissionMemberResponse;
import me.bombom.api.v1.permission.service.AdminPermissionService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest(controllers = AdminPermissionController.class)
@Import(LoginAdminTestConfig.class)
class AdminPermissionControllerTest extends ControllerTestSupport {

    @MockitoBean
    private AdminPermissionService adminPermissionService;

    @Test
    void 권한_보유자_목록을_조회한다() throws Exception {
        // given
        given(adminPermissionService.getPermissionMembers(AdminPermissionType.INQUIRY_SUPER_PERMISSION))
                .willReturn(List.of(new AdminPermissionMemberResponse(1L, "상추", "sangchu@example.com")));

        // when & then
        mockMvc.perform(get("/admin/api/v1/permissions/INQUIRY_SUPER_PERMISSION/members"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].memberId").value(1L))
                .andExpect(jsonPath("$[0].nickname").value("상추"))
                .andExpect(jsonPath("$[0].email").value("sangchu@example.com"));
    }

    @Test
    void 존재하지_않는_권한_코드면_400을_반환한다() throws Exception {
        // when & then
        mockMvc.perform(get("/admin/api/v1/permissions/UNKNOWN/members"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(adminPermissionService);
    }

    @Test
    void 권한을_부여하면_204를_반환한다() throws Exception {
        // when & then
        mockMvc.perform(put("/admin/api/v1/permissions/INQUIRY_SUPER_PERMISSION/members/2"))
                .andExpect(status().isNoContent());
        verify(adminPermissionService).grantPermission(
                argThat(admin -> admin.getId().equals(LoginAdminTestConfig.LOGIN_ADMIN_ID)),
                eq(AdminPermissionType.INQUIRY_SUPER_PERMISSION),
                eq(2L));
    }

    @Test
    void 권한을_회수하면_204를_반환한다() throws Exception {
        // when & then
        mockMvc.perform(delete("/admin/api/v1/permissions/INQUIRY_SUPER_PERMISSION/members/2"))
                .andExpect(status().isNoContent());
        verify(adminPermissionService).revokePermission(
                argThat(admin -> admin.getId().equals(LoginAdminTestConfig.LOGIN_ADMIN_ID)),
                eq(AdminPermissionType.INQUIRY_SUPER_PERMISSION),
                eq(2L));
    }
}
