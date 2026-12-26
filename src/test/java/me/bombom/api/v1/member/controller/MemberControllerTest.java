package me.bombom.api.v1.member.controller;

import me.bombom.api.v1.common.resolver.LoginMember;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.member.dto.GetMemberResponse;
import me.bombom.api.v1.member.dto.MembersOptionsRequest;
import me.bombom.api.v1.member.dto.MyInfoResponse;
import me.bombom.api.v1.member.dto.UpdateRoleRequest;
import me.bombom.api.v1.member.enums.Gender;
import me.bombom.api.v1.member.service.MemberService;
import me.bombom.api.v1.permission.domain.AdminPermissionType;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.core.MethodParameter;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

@WebMvcTest(controllers = MemberController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(MemberControllerTest.LoginMemberResolverTestConfig.class)
class MemberControllerTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private MemberService memberService;

        @MockitoBean
        private JpaMetamodelMappingContext jpaMappingContext;

        @Test
        void 회원_목록_조회_name_role_필터_페이징_적용() throws Exception {
                // given
                String name = "kim";
                String email = "kim@email.com";
                String role = "ADMIN";
                PageRequest pageRequest = PageRequest.of(0, 2);
                Page<GetMemberResponse> page = new PageImpl<>(
                                List.of(new GetMemberResponse(1L, name, email, role)),
                                pageRequest,
                                1);

                given(memberService.getMembers(
                                argThat(req -> req.name().equals(name) && req.role().equals(role)),
                                any(PageRequest.class))).willReturn(page);

                // when, then
                mockMvc.perform(get("/admin/api/v1/members")
                                .param("name", name)
                                .param("role", role)
                                .param("page", "0")
                                .param("size", "2"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.content[0].nickname").value(name))
                                .andExpect(jsonPath("$.content[0].role").value(role));

                verify(memberService).getMembers(any(MembersOptionsRequest.class), any(PageRequest.class));
        }

        @Test
        void 회원_역할_변경() throws Exception {
                // given
                Long memberId = 10L;
                String authority = "ADMIN";
                String body = """
                                {"authority":"%s"}
                                """.formatted(authority);

                // when, then
                mockMvc.perform(patch("/admin/api/v1/members/{id}/role", memberId)
                                .contentType("application/json")
                                .content(body))
                                .andExpect(status().isNoContent());

                verify(memberService).updateRole(eq(memberId), any(UpdateRoleRequest.class));
        }

        @Test
        void 로그인한_어드민_정보_조회() throws Exception {
                // given
                given(memberService.getMyInfo(argThat(member -> member.getId().equals(1L))))
                                .willReturn(new MyInfoResponse(1L, "local-admin", "local@bombom.me",
                                                List.of(AdminPermissionType.INQUIRY_SUPER_PERMISSION)));

                // when, then
                mockMvc.perform(get("/admin/api/v1/members/me"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.id").value(1L))
                                .andExpect(jsonPath("$.nickname").value("local-admin"))
                                .andExpect(jsonPath("$.email").value("local@bombom.me"))
                                .andExpect(jsonPath("$.permissions[0]").value("INQUIRY_SUPER_PERMISSION"))
                                .andExpect(jsonPath("$.role").doesNotExist());
        }

        @TestConfiguration
        static class LoginMemberResolverTestConfig implements WebMvcConfigurer {

                @Override
                public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
                        resolvers.add(new HandlerMethodArgumentResolver() {
                                @Override
                                public boolean supportsParameter(MethodParameter parameter) {
                                        return parameter.hasParameterAnnotation(LoginMember.class)
                                                        && parameter.getParameterType().equals(Member.class);
                                }

                                @Override
                                public Object resolveArgument(
                                                MethodParameter parameter,
                                                ModelAndViewContainer mavContainer,
                                                NativeWebRequest webRequest,
                                                WebDataBinderFactory binderFactory) {
                                        return Member.builder()
                                                        .id(1L)
                                                        .provider("local")
                                                        .providerId("local")
                                                        .email("local@bombom.me")
                                                        .nickname("local-admin")
                                                        .gender(Gender.MALE)
                                                        .roleId(2L)
                                                        .build();
                                }
                        });
                }
        }
}
