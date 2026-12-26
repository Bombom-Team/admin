package me.bombom.api.v1.member.service;

import me.bombom.api.v1.common.config.QuerydslConfig;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.member.domain.Role;
import me.bombom.api.v1.member.dto.GetMemberResponse;
import me.bombom.api.v1.member.dto.MembersOptionsRequest;
import me.bombom.api.v1.member.dto.MyInfoResponse;
import me.bombom.api.v1.member.dto.UpdateRoleRequest;
import me.bombom.api.v1.member.fixture.MemberFixture;
import me.bombom.api.v1.member.repository.MemberRepository;
import me.bombom.api.v1.member.repository.RoleRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import me.bombom.api.v1.permission.domain.AdminPermissionType;
import me.bombom.api.v1.permission.domain.AdminPermission;
import me.bombom.api.v1.permission.repository.AdminPermissionRepository;
import me.bombom.api.v1.permission.service.AdminPermissionService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

@DataJpaTest
@Import({ MemberService.class, AdminPermissionService.class, QuerydslConfig.class })
class MemberServiceTest {

    @Autowired
    private MemberService memberService;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AdminPermissionRepository adminPermissionRepository;

    @Test
    void 회원_목록_조회_name_role_필터_적용() {
        // given
        Role admin = roleRepository.save(MemberFixture.createRole("ADMIN"));
        Role user = roleRepository.save(MemberFixture.createRole("USER"));
        memberRepository.saveAll(List.of(
                MemberFixture.createMemberWithRole("kim", admin.getId()),
                MemberFixture.createMemberWithRole("lee", user.getId())));
        MembersOptionsRequest req = new MembersOptionsRequest("kim", "ADMIN");

        // when
        Page<GetMemberResponse> page = memberService.getMembers(req, PageRequest.of(0, 10));
        GetMemberResponse first = page.getContent().getFirst();

        // then
        assertSoftly(softly -> {
            softly.assertThat(first.nickname()).isEqualTo("kim");
            softly.assertThat(first.role()).isEqualTo("ADMIN");
        });
    }

    @Test
    void 회원_역할_변경_성공() {
        // given
        Role admin = roleRepository.save(MemberFixture.createRole("ADMIN"));
        Role user = roleRepository.save(MemberFixture.createRole("USER"));
        Member member = memberRepository.save(MemberFixture.createMemberWithRole("hong", user.getId()));

        String insertSession = """
                INSERT INTO SPRING_SESSION
                    (PRIMARY_ID, SESSION_ID, CREATION_TIME, LAST_ACCESS_TIME, MAX_INACTIVE_INTERVAL, EXPIRY_TIME, PRINCIPAL_NAME)
                VALUES (?, ?, 0, 0, 60, 60000, ?)
                """;
        jdbcTemplate.update(insertSession, "session-1", "id-1", "hong");
        jdbcTemplate.update(insertSession, "session-2", "id-2", "hong");
        jdbcTemplate.update(insertSession, "session-3", "id-3", "lee");

        // when
        memberService.updateRole(member.getId(), new UpdateRoleRequest("ADMIN"));
        Member updated = memberRepository.findById(member.getId()).orElseThrow();

        // then
        assertThat(updated.getRoleId()).isEqualTo(admin.getId());
        assertThat(jdbcTemplate.queryForList("SELECT PRINCIPAL_NAME FROM SPRING_SESSION", String.class))
                .containsExactly("lee");
    }

    @Test
    void 회원이_없으면_예외() {
        // when, then
        assertThatThrownBy(() -> memberService.updateRole(999L, new UpdateRoleRequest("ADMIN")))
                .isInstanceOf(CIllegalArgumentException.class)
                .hasMessageContaining(ErrorDetail.ENTITY_NOT_FOUND.getMessage());
    }

    @Test
    void 역할이_없으면_예외() {
        // given
        Role role = roleRepository.save(MemberFixture.createRole("USER"));
        Member member = memberRepository.save(MemberFixture.createMemberWithRole("park", role.getId()));

        // when, then
        assertThatThrownBy(() -> memberService.updateRole(member.getId(), new UpdateRoleRequest("ADMIN")))
                .isInstanceOf(CIllegalArgumentException.class)
                .hasMessageContaining(ErrorDetail.ENTITY_NOT_FOUND.getMessage());
    }

    @Test
    void 로그인한_어드민_정보를_조회한다() {
        // given
        Member member = memberRepository.save(MemberFixture.createMember("sangchu"));

        // when
        MyInfoResponse response = memberService.getMyInfo(member);

        // then
        assertSoftly(softly -> {
            softly.assertThat(response.id()).isEqualTo(member.getId());
            softly.assertThat(response.nickname()).isEqualTo("sangchu");
            softly.assertThat(response.email()).isEqualTo("sangchu@example.com");
            softly.assertThat(response.permissions()).isEmpty();
        });
    }

    @Test
    void 어드민을_일반_회원으로_바꾸면_보유한_권한이_모두_회수된다() {
        // given
        roleRepository.save(MemberFixture.createRole("ADMIN"));
        Role user = roleRepository.save(MemberFixture.createRole("USER"));
        Member member = memberRepository.save(MemberFixture.createMemberWithRole("hong", 2L));
        Member other = memberRepository.save(MemberFixture.createMemberWithRole("lee", 2L));
        savePermission(member);
        savePermission(other);

        // when
        memberService.updateRole(member.getId(), new UpdateRoleRequest("USER"));

        // then
        assertThat(memberRepository.findById(member.getId()).orElseThrow().getRoleId()).isEqualTo(user.getId());
        assertThat(adminPermissionRepository.findAllByMemberIdOrderByPermission(member.getId())).isEmpty();
        assertThat(adminPermissionRepository.findAllByMemberIdOrderByPermission(other.getId())).hasSize(1);
    }

    @Test
    void 어드민_역할을_유지하면_보유한_권한이_그대로_남는다() {
        // given
        roleRepository.save(MemberFixture.createRole("ADMIN"));
        Member member = memberRepository.save(MemberFixture.createMemberWithRole("hong", 2L));
        savePermission(member);

        // when
        memberService.updateRole(member.getId(), new UpdateRoleRequest("ADMIN"));

        // then
        assertThat(adminPermissionRepository.findAllByMemberIdOrderByPermission(member.getId())).hasSize(1);
    }

    @Test
    void 로그인한_어드민_정보에_보유한_권한_목록이_포함된다() {
        // given
        Member member = memberRepository.save(MemberFixture.createMemberWithRole("sangchu", 2L));
        adminPermissionRepository.save(AdminPermission.builder()
                .memberId(member.getId())
                .permission(AdminPermissionType.INQUIRY_SUPER_PERMISSION)
                .build());

        // when
        MyInfoResponse response = memberService.getMyInfo(member);

        // then
        assertThat(response.permissions()).containsExactly(AdminPermissionType.INQUIRY_SUPER_PERMISSION);
    }

    private void savePermission(Member member) {
        adminPermissionRepository.save(AdminPermission.builder()
                .memberId(member.getId())
                .permission(AdminPermissionType.INQUIRY_SUPER_PERMISSION)
                .build());
    }
}
