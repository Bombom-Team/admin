package me.bombom.api.v1.bomi.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.bomi.domain.BomiImageRole;
import me.bombom.api.v1.bomi.domain.BomiItem;
import me.bombom.api.v1.bomi.domain.BomiItemImage;
import me.bombom.api.v1.bomi.domain.BomiItemOwnership;
import me.bombom.api.v1.bomi.domain.BomiPose;
import me.bombom.api.v1.bomi.dto.request.BomiMembersRequest;
import me.bombom.api.v1.bomi.dto.request.GrantBomiItemRequest;
import me.bombom.api.v1.bomi.dto.response.BomiItemOwnerResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemResponse;
import me.bombom.api.v1.bomi.dto.response.BomiMemberMetricResponse;
import me.bombom.api.v1.bomi.dto.response.GrantBomiItemResponse;
import me.bombom.api.v1.bomi.repository.BomiBadgeRepository;
import me.bombom.api.v1.bomi.repository.BomiItemImageRepository;
import me.bombom.api.v1.bomi.repository.BomiItemOwnerCount;
import me.bombom.api.v1.bomi.repository.BomiItemOwnershipRepository;
import me.bombom.api.v1.bomi.repository.BomiItemRepository;
import me.bombom.api.v1.bomi.repository.BomiRepository;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.member.repository.MemberRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BomiAdminService {

    private static final int MAX_MEMBER_PAGE_SIZE = 100;

    /**
     * 슬롯은 DB에 문자열로 저장되어 DB 정렬이 알파벳 순이 되므로, 슬롯 선언 순서로 메모리에서 정렬한다. 슬롯(선언 순서) → 표시 순서 → id 순으로 정렬한다.
     */
    private static final Comparator<BomiItem> ITEM_ORDER = Comparator.comparing(BomiItem::getSlot)
            .thenComparingInt(BomiItem::getDisplayOrder)
            .thenComparing(BomiItem::getId);

    private final BomiItemRepository bomiItemRepository;
    private final BomiItemImageRepository bomiItemImageRepository;
    private final BomiItemOwnershipRepository bomiItemOwnershipRepository;
    private final BomiRepository bomiRepository;
    private final BomiBadgeRepository bomiBadgeRepository;
    private final MemberRepository memberRepository;
    private final Clock clock;

    /**
     * 아이템, STANDING 기본 이미지, 아이템별 보유자 수를 각각 한 번씩 읽어 묶는다.
     */
    public List<BomiItemResponse> getItems() {
        List<BomiItem> items = bomiItemRepository.findAll()
                .stream()
                .sorted(ITEM_ORDER)
                .toList();
        Map<Long, List<String>> previewImageUrls = bomiItemImageRepository
                .findAllByPoseAndRoleOrderedByZIndex(BomiPose.STANDING, BomiImageRole.BASE)
                .stream()
                .collect(Collectors.groupingBy(
                        BomiItemImage::getItemId,
                        Collectors.mapping(BomiItemImage::getImageUrl, Collectors.toList())
                ));
        Map<Long, Long> ownerCounts = bomiItemOwnershipRepository.countOwnersByItem()
                .stream()
                .collect(Collectors.toMap(BomiItemOwnerCount::getItemId, BomiItemOwnerCount::getOwnerCount));
        return items.stream()
                .map(item -> BomiItemResponse.of(
                        item,
                        previewImageUrls.getOrDefault(item.getId(), List.of()),
                        ownerCounts.getOrDefault(item.getId(), 0L)
                ))
                .toList();
    }

    public Page<BomiItemOwnerResponse> getItemOwners(Long itemId, Pageable pageable) {
        findItem(itemId, "getItemOwners");
        Pageable unsorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return bomiItemOwnershipRepository.findOwners(itemId, unsorted)
                .map(BomiItemOwnerResponse::from);
    }

    /**
     * 부여 대상을 고르기 위한 회원 목록. 고른 지표의 내림차순, 같으면 회원 id 순이다. 요청의 sort가 Pageable의 정렬로도 해석되므로 Pageable에서는 페이지 번호와 크기만 쓴다.
     */
    public Page<BomiMemberMetricResponse> getMembers(BomiMembersRequest request, Pageable pageable) {
        int pageSize = Math.min(pageable.getPageSize(), MAX_MEMBER_PAGE_SIZE);
        Pageable unsorted = PageRequest.of(pageable.getPageNumber(), pageSize);
        boolean includesOwned = request.itemId() != null;
        return bomiBadgeRepository.findMemberMetrics(
                        request.sortOrDefault().name(),
                        request.nameOrNull(),
                        request.itemId(),
                        LocalDate.now(clock).getYear(),
                        unsorted
                )
                .map(view -> BomiMemberMetricResponse.of(view, includesOwned));
    }

    /**
     * 여러 회원에게 한 번에 부여한다. 이미 가진 회원은 건너뛰고, 존재하지 않는 회원이 섞이면 아무에게도 부여하지 않는다. 아이템 행을 잠근 뒤 보유 여부를 조회하므로, 같은 아이템을 동시에 부여해도 뒤
     * 요청은 앞 요청이 넣은 보유를 보고 건너뛴다.
     */
    @Transactional
    public GrantBomiItemResponse grantItem(Long itemId, GrantBomiItemRequest request) {
        BomiItem item = findSpecialItem(itemId, "grantItem");
        Set<Long> memberIds = new HashSet<>(request.memberIds());
        validateMembersExist(memberIds);
        Set<Long> ownerIds = new HashSet<>(bomiItemOwnershipRepository.findAllByItemIdAndMemberIdIn(itemId, memberIds)
                .stream()
                .map(BomiItemOwnership::getMemberId)
                .toList());
        List<Long> newOwnerIds = memberIds.stream()
                .filter(memberId -> isNotIncluded(ownerIds, memberId))
                .toList();
        bomiItemOwnershipRepository.saveAll(newOwnerIds.stream()
                .map(memberId -> BomiItemOwnership.builder()
                        .memberId(memberId)
                        .itemId(item.getId())
                        .build())
                .toList());
        return new GrantBomiItemResponse(newOwnerIds.size(), ownerIds.size());
    }

    /**
     * 보유를 지우고, 착용 중이면 그 슬롯을 비운다. 보유하지 않은 회원이어도 그대로 성공한다.
     */
    @Transactional
    public void revokeItem(Long itemId, Long memberId) {
        findSpecialItem(itemId, "revokeItem");
        bomiItemOwnershipRepository.deleteByItemIdAndMemberId(itemId, memberId);
        bomiRepository.clearEquippedItem(memberId, itemId, LocalDateTime.now(clock));
    }

    /**
     * 부여·회수할 특별 아이템을 잠그고 읽는다. 같은 아이템의 부여·회수는 트랜잭션이 끝날 때까지 한 번에 하나씩 처리된다.
     */
    private BomiItem findSpecialItem(Long itemId, String operation) {
        BomiItem item = bomiItemRepository.findByIdForUpdate(itemId)
                .orElseThrow(() -> itemNotFound(itemId, operation));
        if (item.isBasic()) {
            throw new CIllegalArgumentException(ErrorDetail.INVALID_INPUT_VALUE)
                    .addContext(ErrorContextKeys.OPERATION, operation)
                    .addContext("itemId", itemId)
                    .addContext("reason", "기본 아이템은 모든 회원이 가지고 있어 부여·회수할 수 없습니다");
        }
        if (item.getSlot().isRequired()) {
            throw new CIllegalArgumentException(ErrorDetail.INVALID_INPUT_VALUE)
                    .addContext(ErrorContextKeys.OPERATION, operation)
                    .addContext("itemId", itemId)
                    .addContext("slot", item.getSlot())
                    .addContext("reason", "필수 슬롯 아이템은 회수할 때 대신 입힐 아이템 규칙이 없어 아직 부여·회수할 수 없습니다");
        }
        return item;
    }

    private void validateMembersExist(Set<Long> memberIds) {
        Set<Long> foundIds = new HashSet<>(memberRepository.findAllById(memberIds)
                .stream()
                .map(Member::getId)
                .toList());
        List<Long> missingIds = memberIds.stream()
                .filter(memberId -> isNotIncluded(foundIds, memberId))
                .sorted()
                .toList();
        if (missingIds.isEmpty()) {
            return;
        }
        throw new CIllegalArgumentException(ErrorDetail.INVALID_INPUT_VALUE)
                .addContext(ErrorContextKeys.OPERATION, "grantItem")
                .addContext("missingMemberIds", missingIds)
                .addContext("reason", "존재하지 않거나 탈퇴한 회원이 있습니다");
    }

    private boolean isNotIncluded(Set<Long> memberIds, Long memberId) {
        return !memberIds.contains(memberId);
    }

    private BomiItem findItem(Long itemId, String operation) {
        return bomiItemRepository.findById(itemId)
                .orElseThrow(() -> itemNotFound(itemId, operation));
    }

    private CIllegalArgumentException itemNotFound(Long itemId, String operation) {
        return new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                .addContext(ErrorContextKeys.ENTITY_TYPE, "bomiItem")
                .addContext(ErrorContextKeys.OPERATION, operation)
                .addContext("itemId", itemId);
    }
}
