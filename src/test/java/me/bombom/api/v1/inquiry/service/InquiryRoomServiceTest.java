package me.bombom.api.v1.inquiry.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import java.time.LocalDateTime;
import java.util.List;
import me.bombom.api.v1.common.config.QuerydslConfig;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.inquiry.domain.InquirerType;
import me.bombom.api.v1.inquiry.domain.InquiryMessage;
import me.bombom.api.v1.inquiry.domain.InquiryMessageArrivalNotification;
import me.bombom.api.v1.inquiry.domain.InquiryMessageImage;
import me.bombom.api.v1.inquiry.domain.InquiryRoom;
import me.bombom.api.v1.inquiry.domain.InquirySenderType;
import me.bombom.api.v1.inquiry.domain.InquiryStatus;
import me.bombom.api.v1.inquiry.dto.request.AssignInquiryRoomRequest;
import me.bombom.api.v1.inquiry.dto.request.GetInquiryRoomsRequest;
import me.bombom.api.v1.inquiry.dto.request.UpdateInquiryRoomCategoryRequest;
import me.bombom.api.v1.inquiry.dto.request.UpdateInquiryRoomStatusRequest;
import me.bombom.api.v1.inquiry.dto.response.InquiryRoomResponse;
import me.bombom.api.v1.inquiry.fixture.InquiryCategoryFixture;
import me.bombom.api.v1.inquiry.fixture.InquiryMessageFixture;
import me.bombom.api.v1.inquiry.fixture.InquiryRoomFixture;
import me.bombom.api.v1.inquiry.repository.InquiryCategoryRepository;
import me.bombom.api.v1.inquiry.repository.InquiryMessageArrivalNotificationRepository;
import me.bombom.api.v1.inquiry.repository.InquiryMessageImageRepository;
import me.bombom.api.v1.inquiry.repository.InquiryMessageRepository;
import me.bombom.api.v1.inquiry.repository.InquiryRoomRepository;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.member.fixture.MemberFixture;
import me.bombom.api.v1.member.repository.MemberRepository;
import me.bombom.api.v1.permission.domain.AdminPermissionType;
import me.bombom.api.v1.permission.domain.AdminPermission;
import me.bombom.api.v1.permission.repository.AdminPermissionRepository;
import me.bombom.api.v1.permission.service.AdminPermissionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

@DataJpaTest
@RecordApplicationEvents
@Import({ InquiryRoomService.class, AdminPermissionService.class, QuerydslConfig.class })
class InquiryRoomServiceTest {

    private static final long ADMIN_ROLE_ID = 2L;

    @Autowired
    private InquiryRoomService inquiryRoomService;

    @Autowired
    private InquiryRoomRepository inquiryRoomRepository;

    @Autowired
    private InquiryMessageRepository inquiryMessageRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private InquiryCategoryRepository inquiryCategoryRepository;

    @Autowired
    private InquiryMessageImageRepository inquiryMessageImageRepository;

    @Autowired
    private InquiryMessageArrivalNotificationRepository inquiryMessageArrivalNotificationRepository;

    @Autowired
    private AdminPermissionRepository adminPermissionRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ApplicationEvents applicationEvents;

    @Test
    @DisplayName("상태로 채팅방 목록을 필터링한다.")
    void 채팅방_목록_상태_필터_조회() {
        // given
        InquiryRoom room1 = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));
        InquiryRoom room2 = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(2L, 10L));
        room2.changeStatus(InquiryStatus.DONE);

        GetInquiryRoomsRequest request = new GetInquiryRoomsRequest(List.of(InquiryStatus.UNCONFIRMED), null, null);
        Pageable pageable = PageRequest.of(0, 10);

        // when
        Page<InquiryRoomResponse> result = inquiryRoomService.getRooms(request, pageable);

        // then
        assertSoftly(softly -> {
            softly.assertThat(result.getContent()).hasSize(1);
            softly.assertThat(result.getContent().get(0).id()).isEqualTo(room1.getId());
        });
    }

    @Test
    @DisplayName("담당자로 채팅방 목록을 필터링한다.")
    void 채팅방_목록_담당자_필터_조회() {
        // given
        InquiryRoom room1 = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));
        room1.assign(100L);
        inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(2L, 10L));

        GetInquiryRoomsRequest request = new GetInquiryRoomsRequest(null, 100L, null);

        // when
        Page<InquiryRoomResponse> result = inquiryRoomService.getRooms(request, PageRequest.of(0, 10));

        // then
        assertThat(result.getContent()).hasSize(1);
    }

    @Test
    @DisplayName("채팅방 상세를 조회한다.")
    void 채팅방_상세_조회() {
        // given
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createGuestRoom("guest-uuid", 10L));

        // when
        var response = inquiryRoomService.getRoom(room.getId());

        // then
        assertSoftly(softly -> {
            softly.assertThat(response.guestId()).isEqualTo("guest-uuid");
            softly.assertThat(response.status()).isEqualTo(InquiryStatus.UNCONFIRMED);
        });
    }

    @Test
    @DisplayName("존재하지 않는 채팅방 조회 시 예외가 발생한다.")
    void 존재하지_않는_채팅방_조회_실패() {
        // when & then
        assertThatThrownBy(() -> inquiryRoomService.getRoom(999L))
                .isInstanceOf(CIllegalArgumentException.class)
                .hasMessage(ErrorDetail.ENTITY_NOT_FOUND.getMessage());
    }

    @Test
    @DisplayName("담당자를 지정한다.")
    void 담당자_지정() {
        // given
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));
        Member assignee = memberRepository.save(MemberFixture.createMemberWithRole("담당자", ADMIN_ROLE_ID));

        // when
        inquiryRoomService.assignRoom(room.getId(), new AssignInquiryRoomRequest(assignee.getId(), null));

        // then
        InquiryRoom updated = inquiryRoomRepository.findById(room.getId()).orElseThrow();
        assertThat(updated.getAssigneeId()).isEqualTo(assignee.getId());
    }

    @Test
    void 현재_담당자가_일치하면_다른_어드민으로_변경한다() {
        // given
        Member before = memberRepository.save(MemberFixture.createMemberWithRole("이전담당자", ADMIN_ROLE_ID));
        Member after = memberRepository.save(MemberFixture.createMemberWithRole("새담당자", ADMIN_ROLE_ID));
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));
        room.assign(before.getId());

        // when
        inquiryRoomService.assignRoom(room.getId(), new AssignInquiryRoomRequest(after.getId(), before.getId()));

        // then
        InquiryRoom updated = inquiryRoomRepository.findById(room.getId()).orElseThrow();
        assertThat(updated.getAssigneeId()).isEqualTo(after.getId());
    }

    @Test
    void 현재_담당자가_다르면_담당자_지정은_충돌로_실패한다() {
        // given
        Member other = memberRepository.save(MemberFixture.createMemberWithRole("먼저맡은어드민", ADMIN_ROLE_ID));
        Member me = memberRepository.save(MemberFixture.createMemberWithRole("나", ADMIN_ROLE_ID));
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));
        room.assign(other.getId());

        // when & then
        assertThatThrownBy(() -> inquiryRoomService.assignRoom(
                room.getId(), new AssignInquiryRoomRequest(me.getId(), null)))
                .isInstanceOf(CIllegalArgumentException.class)
                .hasMessage(ErrorDetail.INQUIRY_ASSIGNEE_CHANGED.getMessage());
        assertThat(inquiryRoomRepository.findById(room.getId()).orElseThrow().getAssigneeId())
                .isEqualTo(other.getId());
    }

    @Test
    @DisplayName("존재하지 않는 어드민을 담당자로 지정하려 하면 예외가 발생한다.")
    void 존재하지_않는_담당자_지정_실패() {
        // given
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));

        // when & then
        assertThatThrownBy(() -> inquiryRoomService.assignRoom(room.getId(), new AssignInquiryRoomRequest(999L, null)))
                .isInstanceOf(CIllegalArgumentException.class)
                .hasMessage(ErrorDetail.ENTITY_NOT_FOUND.getMessage());
    }

    @Test
    void 어드민이_아닌_회원은_담당자로_지정할_수_없다() {
        // given
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));
        Member normalMember = memberRepository.save(MemberFixture.createMember("일반회원"));

        // when & then
        assertThatThrownBy(() -> inquiryRoomService.assignRoom(
                room.getId(), new AssignInquiryRoomRequest(normalMember.getId(), null)))
                .isInstanceOf(CIllegalArgumentException.class)
                .hasMessage(ErrorDetail.ENTITY_NOT_FOUND.getMessage());
        assertThat(inquiryRoomRepository.findById(room.getId()).orElseThrow().getAssigneeId()).isNull();
    }

    @Test
    @DisplayName("채팅방 상태를 변경한다.")
    void 상태_변경() {
        // given
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));

        // when
        inquiryRoomService.changeStatus(room.getId(), new UpdateInquiryRoomStatusRequest(InquiryStatus.ON_HOLD));

        // then
        InquiryRoom updated = inquiryRoomRepository.findById(room.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(InquiryStatus.ON_HOLD);
    }

    @Test
    @DisplayName("채팅방의 문의 카테고리를 변경한다.")
    void 카테고리_변경() {
        // given
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));
        var newCategory = inquiryCategoryRepository.save(InquiryCategoryFixture.createCategory("환불"));

        // when
        inquiryRoomService.changeCategory(room.getId(), new UpdateInquiryRoomCategoryRequest(newCategory.getId()));

        // then
        InquiryRoom updated = inquiryRoomRepository.findById(room.getId()).orElseThrow();
        assertThat(updated.getCategoryId()).isEqualTo(newCategory.getId());
    }

    @Test
    @DisplayName("존재하지 않는 카테고리로 변경하려 하면 예외가 발생한다.")
    void 존재하지_않는_카테고리로_변경_실패() {
        // given
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));

        // when & then
        assertThatThrownBy(() -> inquiryRoomService.changeCategory(
                room.getId(), new UpdateInquiryRoomCategoryRequest(999L)))
                .isInstanceOf(CIllegalArgumentException.class)
                .hasMessage(ErrorDetail.ENTITY_NOT_FOUND.getMessage());
    }

    @Test
    @DisplayName("회원 문의방 목록에는 문의자 닉네임/이메일과 담당자 닉네임, 최근 메시지가 채워진다.")
    void 회원_문의방_목록_상세_정보_포함() {
        // given
        Member inquirer = memberRepository.save(MemberFixture.createMember("메이"));
        Member assignee = memberRepository.save(MemberFixture.createMemberWithRole("상추", 2L));

        InquiryRoom room = inquiryRoomRepository.save(
                InquiryRoomFixture.createMemberRoom(inquirer.getId(), 10L));
        room.assign(assignee.getId());

        InquiryMessage message = inquiryMessageRepository.save(
                InquiryMessageFixture.createAdminMessage(room.getId(), assignee.getId(), "안녕하세요"));

        // when
        Page<InquiryRoomResponse> result = inquiryRoomService.getRooms(
                new GetInquiryRoomsRequest(null, null, null), PageRequest.of(0, 10));

        // then
        InquiryRoomResponse response = result.getContent().get(0);
        assertSoftly(softly -> {
            softly.assertThat(response.inquirerType()).isEqualTo(InquirerType.MEMBER);
            softly.assertThat(response.guestId()).isNull();
            softly.assertThat(response.inquirerNickname()).isEqualTo("메이");
            softly.assertThat(response.inquirerEmail()).isEqualTo(inquirer.getEmail());
            softly.assertThat(response.assigneeNickname()).isEqualTo("상추");
            softly.assertThat(response.lastMessage()).isNotNull();
            softly.assertThat(response.lastMessage().content()).isEqualTo("안녕하세요");
            softly.assertThat(response.lastMessage().senderType()).isEqualTo(InquirySenderType.ADMIN);
            softly.assertThat(response.lastMessage().adminNickname()).isEqualTo("상추");
        });
        assertThat(message.getId()).isNotNull();
    }

    @Test
    @DisplayName("게스트 문의방은 guestId가 채워지고 회원 관련 필드는 null이다.")
    void 게스트_문의방_raw_데이터() {
        // given
        inquiryRoomRepository.save(
                InquiryRoomFixture.createGuestRoom("abcdefgh-1111-2222-3333-444444444444", 10L));

        // when
        Page<InquiryRoomResponse> result = inquiryRoomService.getRooms(
                new GetInquiryRoomsRequest(null, null, null), PageRequest.of(0, 10));

        // then
        InquiryRoomResponse response = result.getContent().get(0);
        assertSoftly(softly -> {
            softly.assertThat(response.inquirerType()).isEqualTo(InquirerType.GUEST);
            softly.assertThat(response.guestId()).isEqualTo("abcdefgh-1111-2222-3333-444444444444");
            softly.assertThat(response.inquirerNickname()).isNull();
            softly.assertThat(response.inquirerEmail()).isNull();
            softly.assertThat(response.lastMessage()).isNull();
        });
    }

    @Test
    @DisplayName("담당자가 없거나 메시지가 없는 방은 관련 필드가 null로 채워진다.")
    void 담당자_미배정_메시지_없음() {
        // given
        Member inquirer = memberRepository.save(MemberFixture.createMember("강철원"));
        inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(inquirer.getId(), 10L));

        // when
        Page<InquiryRoomResponse> result = inquiryRoomService.getRooms(
                new GetInquiryRoomsRequest(null, null, null), PageRequest.of(0, 10));

        // then
        InquiryRoomResponse response = result.getContent().get(0);
        assertSoftly(softly -> {
            softly.assertThat(response.assigneeId()).isNull();
            softly.assertThat(response.assigneeNickname()).isNull();
            softly.assertThat(response.lastMessage()).isNull();
        });
    }

    @Test
    @DisplayName("문의자/담당자/발신자 Member가 이미 삭제된 경우 관련 닉네임 필드가 null로 내려간다.")
    void 삭제된_회원_참조_시_닉네임_null() {
        // given
        Long withdrawnMemberId = 999L;
        InquiryRoom room = inquiryRoomRepository.save(
                InquiryRoomFixture.createMemberRoom(withdrawnMemberId, 10L));
        room.assign(withdrawnMemberId);
        inquiryMessageRepository.save(
                InquiryMessageFixture.createAdminMessage(room.getId(), withdrawnMemberId, "안녕하세요"));

        // when
        Page<InquiryRoomResponse> result = inquiryRoomService.getRooms(
                new GetInquiryRoomsRequest(null, null, null), PageRequest.of(0, 10));

        // then
        InquiryRoomResponse response = result.getContent().get(0);
        assertSoftly(softly -> {
            softly.assertThat(response.inquirerType()).isEqualTo(InquirerType.MEMBER);
            softly.assertThat(response.inquirerNickname()).isNull();
            softly.assertThat(response.inquirerEmail()).isNull();
            softly.assertThat(response.assigneeNickname()).isNull();
            softly.assertThat(response.lastMessage().adminNickname()).isNull();
        });
    }

    @Test
    void 현재_담당자가_일치하면_담당자를_해제해_미정이_된다() {
        // given
        Member assignee = memberRepository.save(MemberFixture.createMemberWithRole("담당자", ADMIN_ROLE_ID));
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));
        room.assign(assignee.getId());

        // when
        inquiryRoomService.unassignRoom(room.getId(), assignee.getId());

        // then
        InquiryRoom updated = inquiryRoomRepository.findById(room.getId()).orElseThrow();
        assertThat(updated.getAssigneeId()).isNull();
    }

    @Test
    void 현재_담당자가_다르면_담당자_해제는_충돌로_실패한다() {
        // given
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));
        room.assign(200L);

        // when & then
        assertThatThrownBy(() -> inquiryRoomService.unassignRoom(room.getId(), 100L))
                .isInstanceOf(CIllegalArgumentException.class)
                .hasMessage(ErrorDetail.INQUIRY_ASSIGNEE_CHANGED.getMessage());
        assertThat(inquiryRoomRepository.findById(room.getId()).orElseThrow().getAssigneeId()).isEqualTo(200L);
    }

    @Test
    void 이미_미정인_방을_해제하면_충돌로_실패한다() {
        // given
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));

        // when & then
        assertThatThrownBy(() -> inquiryRoomService.unassignRoom(room.getId(), 100L))
                .isInstanceOf(CIllegalArgumentException.class)
                .hasMessage(ErrorDetail.INQUIRY_ASSIGNEE_CHANGED.getMessage());
    }

    @Test
    void 존재하지_않는_채팅방의_담당자_해제는_실패한다() {
        // when & then
        assertThatThrownBy(() -> inquiryRoomService.unassignRoom(999L, 100L))
                .isInstanceOf(CIllegalArgumentException.class)
                .hasMessageContaining(ErrorDetail.ENTITY_NOT_FOUND.getMessage());
    }

    @Test
    void 권한이_있는_어드민은_채팅방과_메시지_이미지_알림을_함께_삭제한다() {
        // given
        Member admin = saveSuperAdmin();
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));
        InquiryRoom otherRoom = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(2L, 10L));
        InquiryMessage message = inquiryMessageRepository.save(
                InquiryMessageFixture.createAdminMessage(room.getId(), admin.getId(), "답변"));
        InquiryMessage deletedMessage = inquiryMessageRepository.save(
                InquiryMessageFixture.createAdminMessage(room.getId(), admin.getId(), "지운 답변"));
        deletedMessage.delete(LocalDateTime.now());
        InquiryMessage otherMessage = inquiryMessageRepository.save(
                InquiryMessageFixture.createAdminMessage(otherRoom.getId(), admin.getId(), "다른 방"));
        inquiryMessageImageRepository.save(new InquiryMessageImage(message.getId(), "https://s3/inquiry/a.png", 0));
        inquiryMessageImageRepository.save(
                new InquiryMessageImage(deletedMessage.getId(), "https://s3/inquiry/b.png", 0));
        inquiryMessageImageRepository.save(
                new InquiryMessageImage(otherMessage.getId(), "https://s3/inquiry/c.png", 0));
        inquiryMessageArrivalNotificationRepository.save(new InquiryMessageArrivalNotification(1L, message.getId()));
        inquiryMessageArrivalNotificationRepository.save(
                new InquiryMessageArrivalNotification(2L, otherMessage.getId()));

        // when
        inquiryRoomService.deleteRoom(admin, room.getId());

        // then
        assertSoftly(softly -> {
            softly.assertThat(inquiryRoomRepository.existsById(room.getId())).isFalse();
            softly.assertThat(countRows("inquiry_message", "room_id", room.getId())).isZero();
            softly.assertThat(inquiryMessageImageRepository.findAll())
                    .extracting(InquiryMessageImage::getImageUrl)
                    .containsExactly("https://s3/inquiry/c.png");
            softly.assertThat(inquiryMessageArrivalNotificationRepository.findAll())
                    .extracting(InquiryMessageArrivalNotification::getMessageId)
                    .containsExactly(otherMessage.getId());
            softly.assertThat(inquiryRoomRepository.existsById(otherRoom.getId())).isTrue();
            softly.assertThat(countRows("inquiry_message", "room_id", otherRoom.getId())).isEqualTo(1);
        });
    }

    @Test
    void 채팅방을_삭제하면_삭제한_이미지_URL로_이벤트를_발행한다() {
        // given
        Member admin = saveSuperAdmin();
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));
        InquiryMessage message = inquiryMessageRepository.save(
                InquiryMessageFixture.createAdminMessage(room.getId(), admin.getId(), "답변"));
        inquiryMessageImageRepository.save(new InquiryMessageImage(message.getId(), "https://s3/inquiry/a.png", 0));
        inquiryMessageImageRepository.save(new InquiryMessageImage(message.getId(), "https://s3/inquiry/b.png", 1));

        // when
        inquiryRoomService.deleteRoom(admin, room.getId());

        // then
        assertThat(applicationEvents.stream(InquiryRoomDeletedEvent.class))
                .singleElement()
                .satisfies(event -> {
                    assertThat(event.roomId()).isEqualTo(room.getId());
                    assertThat(event.imageUrls())
                            .containsExactlyInAnyOrder("https://s3/inquiry/a.png", "https://s3/inquiry/b.png");
                });
    }

    @Test
    void 다른_채팅방이_함께_쓰는_이미지는_삭제_태그_대상에서_뺀다() {
        // given
        Member admin = saveSuperAdmin();
        InquiryRoom otherRoom = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(2L, 10L));
        InquiryMessage otherMessage = inquiryMessageRepository.save(
                InquiryMessageFixture.createAdminMessage(otherRoom.getId(), admin.getId(), "다른 방 답변"));
        inquiryMessageImageRepository.save(
                new InquiryMessageImage(otherMessage.getId(), "https://s3/inquiry/shared.png", 0));
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));
        InquiryMessage message = inquiryMessageRepository.save(
                InquiryMessageFixture.createAdminMessage(room.getId(), admin.getId(), "답변"));
        inquiryMessageImageRepository.save(new InquiryMessageImage(message.getId(), "https://s3/inquiry/shared.png", 0));
        inquiryMessageImageRepository.save(new InquiryMessageImage(message.getId(), "https://s3/inquiry/own.png", 1));

        // when
        inquiryRoomService.deleteRoom(admin, room.getId());

        // then
        assertThat(applicationEvents.stream(InquiryRoomDeletedEvent.class))
                .singleElement()
                .satisfies(event -> assertThat(event.imageUrls()).containsExactly("https://s3/inquiry/own.png"));
    }

    @Test
    void 모든_이미지를_다른_채팅방이_함께_쓰면_이벤트를_발행하지_않는다() {
        // given
        Member admin = saveSuperAdmin();
        InquiryRoom otherRoom = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(2L, 10L));
        InquiryMessage otherMessage = inquiryMessageRepository.save(
                InquiryMessageFixture.createAdminMessage(otherRoom.getId(), admin.getId(), "다른 방 답변"));
        inquiryMessageImageRepository.save(
                new InquiryMessageImage(otherMessage.getId(), "https://s3/inquiry/shared.png", 0));
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));
        InquiryMessage message = inquiryMessageRepository.save(
                InquiryMessageFixture.createAdminMessage(room.getId(), admin.getId(), "답변"));
        inquiryMessageImageRepository.save(new InquiryMessageImage(message.getId(), "https://s3/inquiry/shared.png", 0));

        // when
        inquiryRoomService.deleteRoom(admin, room.getId());

        // then
        assertThat(applicationEvents.stream(InquiryRoomDeletedEvent.class)).isEmpty();
    }

    @Test
    void 이미지가_없는_채팅방을_삭제하면_이벤트를_발행하지_않는다() {
        // given
        Member admin = saveSuperAdmin();
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));

        // when
        inquiryRoomService.deleteRoom(admin, room.getId());

        // then
        assertThat(inquiryRoomRepository.existsById(room.getId())).isFalse();
        assertThat(applicationEvents.stream(InquiryRoomDeletedEvent.class)).isEmpty();
    }

    @Test
    void 권한이_없는_어드민이_채팅방을_삭제하면_403_예외가_발생하고_삭제하지_않는다() {
        // given
        Member admin = memberRepository.save(MemberFixture.createMemberWithRole("admin", ADMIN_ROLE_ID));
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));

        // when & then
        assertThatThrownBy(() -> inquiryRoomService.deleteRoom(admin, room.getId()))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.HANDLE_ACCESS_DENIED);
        assertThat(inquiryRoomRepository.existsById(room.getId())).isTrue();
    }

    @Test
    void 존재하지_않는_채팅방을_삭제하면_404_예외가_발생한다() {
        // given
        Member admin = saveSuperAdmin();

        // when & then
        assertThatThrownBy(() -> inquiryRoomService.deleteRoom(admin, 999L))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.ENTITY_NOT_FOUND);
    }

    private Member saveSuperAdmin() {
        Member admin = memberRepository.save(MemberFixture.createMemberWithRole("superadmin", ADMIN_ROLE_ID));
        adminPermissionRepository.save(AdminPermission.builder()
                .memberId(admin.getId())
                .permission(AdminPermissionType.INQUIRY_SUPER_PERMISSION)
                .build());
        return admin;
    }

    // soft delete된 메시지는 엔티티 조회에서 빠지므로 테이블을 직접 센다
    private int countRows(String table, String column, Long value) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE " + column + " = ?", Integer.class, value);
    }
}
