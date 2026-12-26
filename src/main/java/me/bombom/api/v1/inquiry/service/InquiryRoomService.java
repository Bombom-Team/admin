package me.bombom.api.v1.inquiry.service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.inquiry.domain.InquirerType;
import me.bombom.api.v1.inquiry.domain.InquiryMessage;
import me.bombom.api.v1.inquiry.domain.InquiryMessageImage;
import me.bombom.api.v1.inquiry.domain.InquiryRoom;
import me.bombom.api.v1.inquiry.domain.InquirySenderType;
import me.bombom.api.v1.inquiry.dto.request.AssignInquiryRoomRequest;
import me.bombom.api.v1.inquiry.dto.request.GetInquiryRoomsRequest;
import me.bombom.api.v1.inquiry.dto.request.UpdateInquiryRoomCategoryRequest;
import me.bombom.api.v1.inquiry.dto.request.UpdateInquiryRoomStatusRequest;
import me.bombom.api.v1.inquiry.dto.response.InquiryRoomDetailResponse;
import me.bombom.api.v1.inquiry.dto.response.InquiryRoomResponse;
import me.bombom.api.v1.inquiry.dto.response.LastMessageResponse;
import me.bombom.api.v1.inquiry.repository.InquiryCategoryRepository;
import me.bombom.api.v1.inquiry.repository.InquiryMessageArrivalNotificationRepository;
import me.bombom.api.v1.inquiry.repository.InquiryMessageImageRepository;
import me.bombom.api.v1.inquiry.repository.InquiryMessageRepository;
import me.bombom.api.v1.inquiry.repository.InquiryRoomRepository;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.member.repository.MemberRepository;
import me.bombom.api.v1.permission.domain.AdminPermissionType;
import me.bombom.api.v1.permission.service.AdminPermissionService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InquiryRoomService {

    private static final long ADMIN_ROLE_ID = 2L;

    private final InquiryRoomRepository inquiryRoomRepository;
    private final InquiryMessageRepository inquiryMessageRepository;
    private final InquiryCategoryRepository inquiryCategoryRepository;
    private final MemberRepository memberRepository;
    private final InquiryMessageImageRepository inquiryMessageImageRepository;
    private final InquiryMessageArrivalNotificationRepository inquiryMessageArrivalNotificationRepository;
    private final AdminPermissionService adminPermissionService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public void assignRoom(Long roomId, AssignInquiryRoomRequest request) {
        validateAssigneeIsAdmin(request.assigneeId());
        InquiryRoom room = getRoomByIdForUpdate(roomId);
        validateCurrentAssignee(room, request.currentAssigneeId());
        room.assign(request.assigneeId());
    }

    @Transactional
    public void unassignRoom(Long roomId, Long currentAssigneeId) {
        InquiryRoom room = getRoomByIdForUpdate(roomId);
        validateCurrentAssignee(room, currentAssigneeId);
        room.unassign();
    }

    public Page<InquiryRoomResponse> getRooms(GetInquiryRoomsRequest request, Pageable pageable) {
        Page<InquiryRoom> rooms = inquiryRoomRepository.findRoomsForAdmin(request, pageable);
        List<InquiryRoom> roomContent = rooms.getContent();

        List<Long> roomIds = roomContent.stream().map(InquiryRoom::getId).toList();
        Map<Long, InquiryMessage> latestMessageByRoomId = inquiryMessageRepository
                .findLatestMessagesByRoomIds(roomIds).stream()
                .collect(Collectors.toMap(InquiryMessage::getRoomId, Function.identity()));

        Map<Long, Member> memberById = findRelatedMembers(roomContent, latestMessageByRoomId);

        List<InquiryRoomResponse> content = roomContent.stream()
                .map(room -> toResponse(room, latestMessageByRoomId.get(room.getId()), memberById))
                .toList();

        return new PageImpl<>(content, pageable, rooms.getTotalElements());
    }

    public InquiryRoomDetailResponse getRoom(Long roomId) {
        return InquiryRoomDetailResponse.from(getRoomById(roomId));
    }

    public InquiryRoom getRoomById(Long roomId) {
        return inquiryRoomRepository.findById(roomId)
                .orElseThrow(() -> new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                        .addContext(ErrorContextKeys.ENTITY_TYPE, "inquiryRoom"));
    }

    @Transactional
    public void changeStatus(Long roomId, UpdateInquiryRoomStatusRequest request) {
        InquiryRoom room = getRoomById(roomId);
        room.changeStatus(request.status());
    }

    @Transactional
    public void changeCategory(Long roomId, UpdateInquiryRoomCategoryRequest request) {
        InquiryRoom room = getRoomById(roomId);
        validateCategoryExists(request.categoryId());
        room.changeCategory(request.categoryId());
    }

    // 알림 → 이미지 → 메시지(soft delete 포함) → 방 순서로 직접 지운다
    @Transactional
    public void deleteRoom(Member admin, Long roomId) {
        adminPermissionService.validatePermission(admin.getId(), AdminPermissionType.INQUIRY_SUPER_PERMISSION);
        getRoomByIdForUpdate(roomId);
        List<String> imageUrls = deleteMessagesAndGetRelatedImages(roomId);
        inquiryRoomRepository.deleteById(roomId);
        publishRoomDeletedEvent(roomId, imageUrls);
    }

    // 지운 메시지에 달려 있던 이미지 URL을 반환한다. S3 객체는 커밋 이후 이벤트에서 처리한다
    private List<String> deleteMessagesAndGetRelatedImages(Long roomId) {
        List<Long> messageIds = inquiryMessageRepository.findAllIdsIncludingDeletedByRoomIdForUpdate(roomId);
        if (messageIds.isEmpty()) {
            return List.of();
        }
        // 일반 조회는 앞선 권한 확인 때 고정된 스냅샷을 읽어, 그 사이 커밋된 이미지를 놓친다. 메시지 id처럼 잠금 읽기로 최신 행을 읽는다
        List<String> imageUrls = inquiryMessageImageRepository.findAllByMessageIdInForUpdate(messageIds)
                .stream()
                .map(InquiryMessageImage::getImageUrl)
                .toList();
        inquiryMessageArrivalNotificationRepository.deleteAllByMessageIdIn(messageIds);
        inquiryMessageImageRepository.deleteAllByMessageIdIn(messageIds);
        inquiryMessageRepository.deleteAllIncludingDeletedByRoomId(roomId);
        return excludeImagesReferencedByOtherRooms(imageUrls);
    }

    // 같은 이미지 URL을 다른 방의 메시지가 아직 쓰고 있으면, 그 S3 객체에는 삭제 태그를 붙이지 않는다
    private List<String> excludeImagesReferencedByOtherRooms(List<String> imageUrls) {
        if (imageUrls.isEmpty()) {
            return imageUrls;
        }
        Set<String> stillReferenced = new HashSet<>(inquiryMessageImageRepository.findReferencedImageUrls(imageUrls));
        return imageUrls.stream()
                .distinct()
                .filter(Predicate.not(stillReferenced::contains))
                .toList();
    }

    private void publishRoomDeletedEvent(Long roomId, List<String> imageUrls) {
        if (imageUrls.isEmpty()) {
            return;
        }
        eventPublisher.publishEvent(new InquiryRoomDeletedEvent(roomId, imageUrls));
    }

    // 채팅방과 관련이 있는 유저(문의자, 담당자, 담당자 아닌 어드민) 정보를 조회한다
    private Map<Long, Member> findRelatedMembers(
            List<InquiryRoom> rooms, Map<Long, InquiryMessage> latestMessageByRoomId) {
        Set<Long> memberIds = new HashSet<>();
        for (InquiryRoom room : rooms) {
            if (room.getMemberId() != null) {
                memberIds.add(room.getMemberId());
            }
            if (room.getAssigneeId() != null) {
                memberIds.add(room.getAssigneeId());
            }
        }
        for (InquiryMessage message : latestMessageByRoomId.values()) {
            if (message.getAdminId() != null) {
                memberIds.add(message.getAdminId());
            }
        }
        if (memberIds.isEmpty()) {
            return Map.of();
        }
        return memberRepository.findAllById(memberIds).stream()
                .collect(Collectors.toMap(Member::getId, Function.identity()));
    }

    private InquiryRoomResponse toResponse(
            InquiryRoom room,
            InquiryMessage latestMessage,
            Map<Long, Member> memberById) {
        InquirerType inquirerType = room.getMemberId() != null ? InquirerType.MEMBER : InquirerType.GUEST;
        Member inquirer = room.getMemberId() != null ? memberById.get(room.getMemberId()) : null;

        String inquirerNickname = inquirer != null ? inquirer.getNickname() : null;
        String inquirerEmail = inquirer != null ? inquirer.getEmail() : null;

        Member assignee = room.getAssigneeId() != null ? memberById.get(room.getAssigneeId()) : null;
        String assigneeNickname = assignee != null ? assignee.getNickname() : null;

        LastMessageResponse lastMessage = null;
        if (latestMessage != null) {
            String adminNickname = null;
            if (latestMessage.getSenderType() == InquirySenderType.ADMIN) {
                Member sender = memberById.get(latestMessage.getAdminId());
                adminNickname = sender != null ? sender.getNickname() : null;
            }
            lastMessage = LastMessageResponse.of(latestMessage, adminNickname);
        }

        return InquiryRoomResponse.of(room, assigneeNickname, inquirerType, inquirerNickname, inquirerEmail,
                lastMessage);
    }

    private void validateCategoryExists(Long categoryId) {
        if (!inquiryCategoryRepository.existsById(categoryId)) {
            throw new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                    .addContext(ErrorContextKeys.ENTITY_TYPE, "inquiryCategory");
        }
    }

    private void validateAssigneeIsAdmin(Long assigneeId) {
        if (!memberRepository.existsByIdAndRoleId(assigneeId, ADMIN_ROLE_ID)) {
            throw new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                    .addContext(ErrorContextKeys.ENTITY_TYPE, "admin")
                    .addContext("assigneeId", assigneeId);
        }
    }

    // 담당자를 읽고 바꾸는 쓰기 작업은 행 락으로 직렬화해서, 동시에 들어온 다른 요청의 담당자 변경을 덮어쓰지 않게 한다
    public InquiryRoom getRoomByIdForUpdate(Long roomId) {
        return inquiryRoomRepository.findByIdForUpdate(roomId)
                .orElseThrow(() -> new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                        .addContext(ErrorContextKeys.ENTITY_TYPE, "inquiryRoom"));
    }

    private void validateCurrentAssignee(InquiryRoom room, Long currentAssigneeId) {
        if (!Objects.equals(room.getAssigneeId(), currentAssigneeId)) {
            throw new CIllegalArgumentException(ErrorDetail.INQUIRY_ASSIGNEE_CHANGED)
                    .addContext(ErrorContextKeys.ENTITY_TYPE, "inquiryRoom")
                    .addContext("roomId", room.getId())
                    .addContext("currentAssigneeId", currentAssigneeId)
                    .addContext("actualAssigneeId", room.getAssigneeId());
        }
    }
}
