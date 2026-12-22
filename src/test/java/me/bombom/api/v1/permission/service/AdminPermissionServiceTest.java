package me.bombom.api.v1.permission.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import me.bombom.api.v1.common.config.QuerydslConfig;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.member.domain.Role;
import me.bombom.api.v1.member.fixture.MemberFixture;
import me.bombom.api.v1.member.repository.MemberRepository;
import me.bombom.api.v1.member.repository.RoleRepository;
import me.bombom.api.v1.permission.domain.AdminPermissionType;
import me.bombom.api.v1.permission.domain.AdminPermission;
import me.bombom.api.v1.permission.dto.response.AdminPermissionMemberResponse;
import me.bombom.api.v1.permission.repository.AdminPermissionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import({ AdminPermissionService.class, QuerydslConfig.class })
class AdminPermissionServiceTest {

    private static final AdminPermissionType PERMISSION = AdminPermissionType.INQUIRY_SUPER_PERMISSION;

    @Autowired
    private AdminPermissionService adminPermissionService;

    @Autowired
    private AdminPermissionRepository adminPermissionRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private RoleRepository roleRepository;

    private Role adminRole;

    private Role userRole;

    @BeforeEach
    void setUp() {
        adminRole = roleRepository.save(MemberFixture.createRole("ADMIN"));
        userRole = roleRepository.save(MemberFixture.createRole("USER"));
    }

    @Test
    void 회원이_가진_권한_목록을_조회한다() {
        // given
        Member admin = saveAdmin("admin");
        grant(admin, PERMISSION);

        // when
        List<AdminPermissionType> permissions = adminPermissionService.getPermissions(admin.getId());

        // then
        assertThat(permissions).containsExactly(PERMISSION);
    }

    @Test
    void 권한이_없으면_빈_목록을_반환한다() {
        // given
        Member admin = saveAdmin("admin");

        // when
        List<AdminPermissionType> permissions = adminPermissionService.getPermissions(admin.getId());

        // then
        assertThat(permissions).isEmpty();
    }

    @Test
    void 권한_보유자_목록을_조회한다() {
        // given
        Member first = saveAdmin("first");
        Member second = saveAdmin("second");
        saveAdmin("none");
        grant(first, PERMISSION);
        grant(second, PERMISSION);

        // when
        List<AdminPermissionMemberResponse> members = adminPermissionService.getPermissionMembers(PERMISSION);

        // then
        assertThat(members).extracting(AdminPermissionMemberResponse::nickname)
                .containsExactly("first", "second");
    }

    @Test
    void 권한이_있으면_검증을_통과한다() {
        // given
        Member admin = saveAdmin("admin");
        grant(admin, PERMISSION);

        // when & then
        adminPermissionService.validatePermission(admin.getId(), PERMISSION);
    }

    @Test
    void 권한이_없으면_검증에서_403_예외가_발생한다() {
        // given
        Member admin = saveAdmin("admin");

        // when & then
        assertThatThrownBy(() -> adminPermissionService.validatePermission(admin.getId(), PERMISSION))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.HANDLE_ACCESS_DENIED);
    }

    @Test
    void 권한_보유자는_다른_어드민에게_권한을_부여할_수_있다() {
        // given
        Member requester = saveAdmin("requester");
        Member target = saveAdmin("target");
        grant(requester, PERMISSION);

        // when
        adminPermissionService.grantPermission(requester, PERMISSION, target.getId());

        // then
        assertThat(adminPermissionRepository.existsByMemberIdAndPermission(target.getId(), PERMISSION))
                .isTrue();
    }

    @Test
    void 이미_권한을_가진_어드민에게_다시_부여해도_성공하고_중복_저장하지_않는다() {
        // given
        Member requester = saveAdmin("requester");
        Member target = saveAdmin("target");
        grant(requester, PERMISSION);
        grant(target, PERMISSION);

        // when
        adminPermissionService.grantPermission(requester, PERMISSION, target.getId());

        // then
        assertThat(adminPermissionRepository.findAllByPermission(PERMISSION)).hasSize(2);
    }

    @Test
    void 권한이_없는_어드민이_부여하면_403_예외가_발생한다() {
        // given
        Member requester = saveAdmin("requester");
        Member target = saveAdmin("target");

        // when & then
        assertThatThrownBy(() -> adminPermissionService.grantPermission(requester, PERMISSION, target.getId()))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.HANDLE_ACCESS_DENIED);
    }

    @Test
    void 어드민이_아닌_회원에게_부여하면_404_예외가_발생한다() {
        // given
        Member requester = saveAdmin("requester");
        Member user = memberRepository.save(MemberFixture.createMemberWithRole("user", userRole.getId()));
        grant(requester, PERMISSION);

        // when & then
        assertThatThrownBy(() -> adminPermissionService.grantPermission(requester, PERMISSION, user.getId()))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.ENTITY_NOT_FOUND);
    }

    @Test
    void 권한_보유자는_다른_어드민의_권한을_회수할_수_있다() {
        // given
        Member requester = saveAdmin("requester");
        Member target = saveAdmin("target");
        grant(requester, PERMISSION);
        grant(target, PERMISSION);

        // when
        adminPermissionService.revokePermission(requester, PERMISSION, target.getId());

        // then
        assertThat(adminPermissionRepository.existsByMemberIdAndPermission(target.getId(), PERMISSION))
                .isFalse();
    }

    @Test
    void 권한이_없는_대상을_회수하면_아무것도_바꾸지_않고_성공한다() {
        // given
        Member requester = saveAdmin("requester");
        Member target = saveAdmin("target");
        grant(requester, PERMISSION);

        // when
        adminPermissionService.revokePermission(requester, PERMISSION, target.getId());

        // then
        assertThat(adminPermissionRepository.findAllByPermission(PERMISSION)).hasSize(1);
    }

    @Test
    void 권한이_없는_어드민이_회수하면_403_예외가_발생한다() {
        // given
        Member requester = saveAdmin("requester");
        Member target = saveAdmin("target");
        grant(target, PERMISSION);

        // when & then
        assertThatThrownBy(() -> adminPermissionService.revokePermission(requester, PERMISSION, target.getId()))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.HANDLE_ACCESS_DENIED);
    }

    @Test
    void 다른_보유자가_있어도_자기_자신의_권한은_회수할_수_없다() {
        // given
        Member requester = saveAdmin("requester");
        Member other = saveAdmin("other");
        grant(requester, PERMISSION);
        grant(other, PERMISSION);

        // when & then
        assertThatThrownBy(() -> adminPermissionService.revokePermission(requester, PERMISSION, requester.getId()))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.SELF_PERMISSION_REVOKE);
        assertThat(adminPermissionRepository.existsByMemberIdAndPermission(requester.getId(), PERMISSION))
                .isTrue();
    }

    private Member saveAdmin(String nickname) {
        return memberRepository.save(MemberFixture.createMemberWithRole(nickname, adminRole.getId()));
    }

    private void grant(Member member, AdminPermissionType permission) {
        adminPermissionRepository.save(AdminPermission.builder()
                .memberId(member.getId())
                .permission(permission)
                .build());
    }
}
