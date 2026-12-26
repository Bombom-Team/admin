package me.bombom.api.v1.inquiry.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import me.bombom.api.v1.common.config.QuerydslConfig;
import me.bombom.api.v1.inquiry.domain.InquiryRoom;
import me.bombom.api.v1.inquiry.domain.InquiryStatus;
import me.bombom.api.v1.inquiry.dto.request.GetInquiryRoomsRequest;
import me.bombom.api.v1.inquiry.fixture.InquiryMessageFixture;
import me.bombom.api.v1.inquiry.fixture.InquiryRoomFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

@DataJpaTest
@Import(QuerydslConfig.class)
class InquiryRoomRepositoryTest {

    @Autowired
    private InquiryRoomRepository inquiryRoomRepository;

    @Autowired
    private InquiryMessageRepository inquiryMessageRepository;

    @Test
    @DisplayName("최신 메시지가 있는 방이 먼저, 없는 방은 방 생성일시 기준으로 정렬된다.")
    void 방_목록_최신_메시지_기준_정렬() throws InterruptedException {
        // given
        InquiryRoom roomWithOldMessage = inquiryRoomRepository.save(
                InquiryRoomFixture.createMemberRoom(1L, 10L));
        inquiryMessageRepository.save(
                InquiryMessageFixture.createAdminMessage(roomWithOldMessage.getId(), 100L, "old message"));

        Thread.sleep(10);
        InquiryRoom newRoomWithoutMessage = inquiryRoomRepository.save(
                InquiryRoomFixture.createMemberRoom(2L, 10L));

        Thread.sleep(10);
        InquiryRoom roomWithRecentMessage = inquiryRoomRepository.save(
                InquiryRoomFixture.createMemberRoom(3L, 10L));
        inquiryMessageRepository.save(
                InquiryMessageFixture.createAdminMessage(roomWithRecentMessage.getId(), 100L, "recent message"));

        GetInquiryRoomsRequest request = new GetInquiryRoomsRequest(null, null, null);

        // when
        Page<InquiryRoom> result = inquiryRoomRepository.findRoomsForAdmin(request, PageRequest.of(0, 10));

        // then
        List<Long> orderedIds = result.getContent().stream().map(InquiryRoom::getId).toList();
        assertThat(orderedIds).containsExactly(
                roomWithRecentMessage.getId(),
                newRoomWithoutMessage.getId(),
                roomWithOldMessage.getId());
    }

    @Test
    void 여러_상태로_필터링하면_해당_상태의_방만_조회된다() {
        // given
        InquiryRoom unconfirmed = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));
        InquiryRoom inProgress = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(2L, 10L));
        inProgress.changeStatus(InquiryStatus.IN_PROGRESS);
        InquiryRoom done = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(3L, 10L));
        done.changeStatus(InquiryStatus.DONE);
        InquiryRoom onHold = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(4L, 10L));
        onHold.changeStatus(InquiryStatus.ON_HOLD);
        inquiryRoomRepository.flush();

        GetInquiryRoomsRequest request = new GetInquiryRoomsRequest(
                List.of(InquiryStatus.UNCONFIRMED, InquiryStatus.IN_PROGRESS), null, null);

        // when
        Page<InquiryRoom> result = inquiryRoomRepository.findRoomsForAdmin(request, PageRequest.of(0, 10));

        // then
        assertThat(result.getContent())
                .extracting(InquiryRoom::getId)
                .containsExactlyInAnyOrder(unconfirmed.getId(), inProgress.getId());
        assertThat(result.getTotalElements()).isEqualTo(2);
    }

    @Test
    void 상태_목록이_비어있으면_전체_방이_조회된다() {
        // given
        inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(1L, 10L));
        InquiryRoom done = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(2L, 10L));
        done.changeStatus(InquiryStatus.DONE);
        inquiryRoomRepository.flush();

        GetInquiryRoomsRequest request = new GetInquiryRoomsRequest(List.of(), null, null);

        // when
        Page<InquiryRoom> result = inquiryRoomRepository.findRoomsForAdmin(request, PageRequest.of(0, 10));

        // then
        assertThat(result.getTotalElements()).isEqualTo(2);
    }
}
