package me.bombom.api.v1.bomi.service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.bomi.domain.BomiImageRole;
import me.bombom.api.v1.bomi.domain.BomiItem;
import me.bombom.api.v1.bomi.domain.BomiItemImage;
import me.bombom.api.v1.bomi.domain.BomiPose;
import me.bombom.api.v1.bomi.dto.response.BomiItemOwnerResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemResponse;
import me.bombom.api.v1.bomi.repository.BomiItemImageRepository;
import me.bombom.api.v1.bomi.repository.BomiItemOwnerCount;
import me.bombom.api.v1.bomi.repository.BomiItemOwnershipRepository;
import me.bombom.api.v1.bomi.repository.BomiItemRepository;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BomiAdminService {

    private final BomiItemRepository bomiItemRepository;
    private final BomiItemImageRepository bomiItemImageRepository;
    private final BomiItemOwnershipRepository bomiItemOwnershipRepository;

    /**
     * 아이템, STANDING 기본 이미지, 아이템별 보유자 수를 각각 한 번씩 읽어 묶는다.
     */
    public List<BomiItemResponse> getItems() {
        List<BomiItem> items = bomiItemRepository.findAll(Sort.by("id"));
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
        return bomiItemOwnershipRepository.findOwners(itemId, pageable)
                .map(BomiItemOwnerResponse::from);
    }

    private BomiItem findItem(Long itemId, String operation) {
        return bomiItemRepository.findById(itemId)
                .orElseThrow(() -> new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                        .addContext(ErrorContextKeys.ENTITY_TYPE, "bomiItem")
                        .addContext(ErrorContextKeys.OPERATION, operation)
                        .addContext("itemId", itemId));
    }
}
