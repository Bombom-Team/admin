package me.bombom.api.v1.bomi.service;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.bomi.domain.BomiImageRole;
import me.bombom.api.v1.bomi.domain.BomiItem;
import me.bombom.api.v1.bomi.domain.BomiItemImage;
import me.bombom.api.v1.bomi.domain.BomiItemUnlockCondition;
import me.bombom.api.v1.bomi.domain.BomiUnlockType;
import me.bombom.api.v1.bomi.domain.BomiPose;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import me.bombom.api.v1.bomi.dto.request.BomiItemOrderRequest;
import me.bombom.api.v1.bomi.dto.request.ChangeBomiItemBasicRequest;
import me.bombom.api.v1.bomi.dto.request.ChangeBomiItemVisibilityRequest;
import me.bombom.api.v1.bomi.dto.request.CreateBomiItemRequest;
import me.bombom.api.v1.bomi.dto.request.CreateBomiItemRequest.Layer;
import me.bombom.api.v1.bomi.dto.request.RenameBomiItemRequest;
import me.bombom.api.v1.bomi.dto.request.SaveBomiUnlockConditionRequest;
import me.bombom.api.v1.bomi.dto.response.BomiImageUploadResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemBasicResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemDeleteResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemVisibilityResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemWearerCountResponse;
import me.bombom.api.v1.bomi.dto.response.SaveBomiUnlockConditionResponse;
import me.bombom.api.v1.bomi.repository.BomiItemImageRepository;
import me.bombom.api.v1.bomi.repository.BomiItemOwnershipRepository;
import me.bombom.api.v1.bomi.repository.BomiItemRepository;
import me.bombom.api.v1.bomi.repository.BomiItemUnlockConditionRepository;
import me.bombom.api.v1.bomi.repository.BomiItemUnlockRepository;
import me.bombom.api.v1.bomi.repository.BomiRepository;
import me.bombom.api.v1.common.config.datasource.DataSourceContextHolder;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.file.dto.StoredFile;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class BomiItemAdminService {

    private static final int MAX_NAME_LENGTH = 50;
    private static final int MAX_LAYER_COUNT = 4;

    private final BomiItemRepository bomiItemRepository;
    private final BomiItemImageRepository bomiItemImageRepository;
    private final BomiAvifValidator bomiAvifValidator;
    private final BomiImageStorage bomiImageStorage;
    private final BomiRepository bomiRepository;
    private final BomiRedresser bomiRedresser;
    private final BomiItemOwnershipRepository bomiItemOwnershipRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final BomiItemUnlockConditionRepository bomiItemUnlockConditionRepository;
    private final BomiItemUnlockRepository bomiItemUnlockRepository;
    private final BomiUnlockBackfillService bomiUnlockBackfillService;

    /**
     * 모든 파일의 AVIF 검사를 끝낸 뒤에 올린다. 하나라도 잘못되면 아무것도 올리지 않는다. 올리는 도중 실패하면 앞서 올린 이미지는 PENDING으로 남아 Lifecycle 규칙이 지운다.
     */
    public BomiImageUploadResponse uploadImages(BomiSlot slot, List<MultipartFile> images) {
        List<MultipartFile> files = images == null ? List.of() : images;
        validateSlot(slot);
        validateLayerCount(files.size());
        List<byte[]> contents = files.stream()
                .map(this::readContent)
                .toList();
        contents.forEach(bomiAvifValidator::validate);
        List<String> imageUrls = contents.stream()
                .map(content -> bomiImageStorage.upload(slot, content))
                .map(StoredFile::fileUrl)
                .toList();
        return new BomiImageUploadResponse(imageUrls);
    }

    /**
     * 검증 → 이미지 태그를 ACTIVE로 변경(S3) → 표시 순서 계산 → INSERT 순서로 저장한다.
     */
    @Transactional
    public BomiItemResponse createItem(CreateBomiItemRequest request) {
        String name = normalizeName(request.name());
        validateItem(request);
        List<String> objectKeys = toObjectKeys(request.layers());
        objectKeys.forEach(bomiImageStorage::activate);

        int displayOrder = bomiItemRepository.findAllBySlotForUpdate(request.slot()).stream()
                .mapToInt(BomiItem::getDisplayOrder)
                .max()
                .orElse(0) + 1;
        BomiItem item = bomiItemRepository.save(BomiItem.builder()
                .name(name)
                .slot(request.slot())
                .isBasic(request.isBasic())
                .isDefault(false)
                .isVisible(true)
                .displayOrder(displayOrder)
                .build());
        List<BomiItemImage> itemImages = bomiItemImageRepository.saveAll(request.layers()
                .stream()
                .map(layer -> BomiItemImage.builder()
                        .itemId(item.getId())
                        .pose(BomiPose.STANDING)
                        .role(layer.role())
                        .imageUrl(layer.imageUrl())
                        .zIndex(layer.zIndex())
                        .build())
                .toList());
        return BomiItemResponse.of(item, itemImages, 0L, null);
    }

    @Transactional
    public void renameItem(Long itemId, RenameBomiItemRequest request) {
        String name = normalizeName(request.name());
        BomiItem item = bomiItemRepository.findByIdForUpdate(itemId)
                .orElseThrow(() -> itemNotFound(itemId));
        item.rename(name);
    }

    @Transactional
    public void reorderItems(BomiItemOrderRequest request) {
        BomiSlot slot = request.slot();
        if (slot == BomiSlot.BODY) {
            throw invalid("맨몸(BODY)은 순서를 바꿀 수 없습니다");
        }
        Map<Long, BomiItem> items = bomiItemRepository.findAllBySlotForUpdate(slot)
                .stream()
                .collect(Collectors.toMap(BomiItem::getId, Function.identity()));
        List<Long> itemIds = request.itemIds();
        if (itemIds.size() != items.size() || !new HashSet<>(itemIds).equals(items.keySet())) {
            throw invalid("슬롯의 아이템 목록이 바뀌었습니다. 새로고침 후 다시 시도해 주세요")
                    .addContext("slot", slot)
                    .addContext("itemIds", itemIds);
        }
        for (int index = 0; index < itemIds.size(); index++) {
            items.get(itemIds.get(index)).changeDisplayOrder(index + 1);
        }
    }

    private void validateItem(CreateBomiItemRequest request) {
        BomiSlot slot = request.slot();
        List<Layer> layers = request.layers();
        validateSlot(slot);
        validateLayerCount(layers.size());
        validateZIndexes(layers);
        validateRoles(slot, layers);
    }

    private void validateSlot(BomiSlot slot) {
        if (slot == BomiSlot.BODY) {
            throw invalid("맨몸(BODY)은 착용 슬롯이 아니라 아이템을 추가할 수 없습니다")
                    .addContext("slot", slot);
        }
    }

    private void validateLayerCount(int count) {
        if (count == 0 || count > MAX_LAYER_COUNT) {
            throw invalid("레이어(이미지)는 1~4개여야 합니다")
                    .addContext("layerCount", count);
        }
    }

    private void validateZIndexes(List<Layer> layers) {
        Set<Integer> zIndexes = new HashSet<>();
        for (Layer layer : layers) {
            if (!zIndexes.add(layer.zIndex())) {
                throw invalid("한 아이템 안에서 zIndex가 겹칠 수 없습니다")
                        .addContext("zIndex", layer.zIndex());
            }
        }
    }

    private void validateRoles(BomiSlot slot, List<Layer> layers) {
        boolean hasBlink = layers.stream()
                .anyMatch(layer -> layer.role() == BomiImageRole.BLINK);
        if (hasBlink && slot != BomiSlot.FACE) {
            throw invalid("깜빡임(BLINK) 이미지는 표정(FACE) 슬롯에만 올릴 수 있습니다")
                    .addContext("slot", slot);
        }
        boolean hasBase = layers.stream()
                .anyMatch(layer -> layer.role() == BomiImageRole.BASE);
        if (!hasBase) {
            throw invalid("기본(BASE) 이미지가 하나 이상 있어야 합니다");
        }
    }

    private List<String> toObjectKeys(List<Layer> layers) {
        List<String> objectKeys = layers.stream()
                .map(layer -> bomiImageStorage.toObjectKey(layer.imageUrl()))
                .toList();
        Set<String> uniqueKeys = new HashSet<>();
        for (String objectKey : objectKeys) {
            if (!uniqueKeys.add(objectKey)) {
                throw invalid("한 아이템 안에서 같은 이미지를 두 레이어에 쓸 수 없습니다")
                        .addContext("objectKey", objectKey);
            }
        }
        return objectKeys;
    }

    private byte[] readContent(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw invalid("이미지 파일을 읽을 수 없습니다")
                    .addContext("filename", file.getOriginalFilename());
        }
    }

    private String normalizeName(String name) {
        String trimmed = name == null ? "" : name.strip();
        int length = trimmed.codePointCount(0, trimmed.length());
        if (length == 0 || length > MAX_NAME_LENGTH) {
            throw invalid("아이템 이름은 앞뒤 공백을 빼고 1~50자여야 합니다")
                    .addContext("nameLength", length);
        }
        return trimmed;
    }

    public BomiItemWearerCountResponse getWearerCount(Long itemId) {
        BomiItem item = bomiItemRepository.findById(itemId)
                .orElseThrow(() -> itemNotFound(itemId));
        if (item.getSlot() == BomiSlot.BODY) {
            return new BomiItemWearerCountResponse(0);
        }
        return new BomiItemWearerCountResponse(bomiRepository.countWearers(item.getSlot(), itemId));
    }

    @Transactional
    public BomiItemVisibilityResponse changeVisibility(Long itemId, ChangeBomiItemVisibilityRequest request) {
        BomiItem item = bomiItemRepository.findByIdForUpdate(itemId)
                .orElseThrow(() -> itemNotFound(itemId));
        if (request.isVisible()) {
            item.changeVisibility(true);
            return new BomiItemVisibilityResponse(true, 0);
        }
        if (item.isDefault() || item.getSlot() == BomiSlot.BODY) {
            throw invalid("기본 아이템과 맨몸(BODY)은 비공개로 바꿀 수 없습니다")
                    .addContext("itemId", itemId);
        }
        item.changeVisibility(false);
        return new BomiItemVisibilityResponse(false, bomiRedresser.redressAllWearers(item));
    }

    /**
     * 기본으로 바꾸면 모든 회원이 갖게 되므로 갈아입힐 회원이 없다. 남아 있는 보유 기록은 지우지 않아, 다시 특별로 바꾸면 그 회원들은 계속 갖는다. 특별로 바꾸면 보유 기록 없이 입고 있던 회원을
     * 갈아입힌다.
     */
    @Transactional
    public BomiItemBasicResponse changeBasic(Long itemId, ChangeBomiItemBasicRequest request) {
        BomiItem item = bomiItemRepository.findByIdForUpdate(itemId)
                .orElseThrow(() -> itemNotFound(itemId));
        if (item.getSlot() == BomiSlot.BODY) {
            throw invalid("맨몸(BODY)은 기본·특별 여부를 바꿀 수 없습니다")
                    .addContext("itemId", itemId);
        }
        if (request.isBasic()) {
            item.changeBasic(true);
            bomiItemUnlockConditionRepository.deleteByItemId(itemId);
            return new BomiItemBasicResponse(true, 0);
        }
        if (item.isDefault()) {
            throw invalid("꾸민 적 없는 회원에게 보여 주는 기본 아이템은 특별로 바꿀 수 없습니다")
                    .addContext("itemId", itemId);
        }
        item.changeBasic(false);
        return new BomiItemBasicResponse(false, bomiRedresser.redressWearersWithoutOwnership(item));
    }

    /**
     * 입고 있던 회원을 갈아입힌 뒤 보유 기록, 이미지 행, 아이템 순서로 지운다. S3 이미지는 커밋 뒤 삭제 태그를 붙여 Lifecycle 규칙이 지운다. DEV DB 요청이면 S3는 건드리지
     * 않는다(DEV·PROD가 같은 버킷을 쓰므로).
     */
    @Transactional
    public BomiItemDeleteResponse deleteItem(Long itemId) {
        BomiItem item = bomiItemRepository.findByIdForUpdate(itemId)
                .orElseThrow(() -> itemNotFound(itemId));
        if (item.isDefault() || item.getSlot() == BomiSlot.BODY) {
            throw invalid("기본 아이템과 맨몸(BODY)은 삭제할 수 없습니다")
                    .addContext("itemId", itemId);
        }
        List<String> imageUrls = bomiItemImageRepository.findAllByItemId(itemId)
                .stream()
                .map(BomiItemImage::getImageUrl)
                .toList();
        // 회원 서버 해금(해금 기록 → 보유), 회수(보유 → 봄이)와 같은 순서로 잠가 데드락을 피한다
        bomiItemUnlockConditionRepository.deleteByItemId(itemId);
        bomiItemUnlockRepository.deleteAllByItemId(itemId);
        int revokedOwnerCount = bomiItemOwnershipRepository.deleteAllByItemId(itemId);
        long redressedCount = bomiRedresser.redressAllWearers(item);
        bomiItemImageRepository.deleteAllByItemId(itemId);
        bomiItemRepository.deleteByIdDirectly(itemId);
        if (!DataSourceContextHolder.DEV.equals(DataSourceContextHolder.getContext())) {
            eventPublisher.publishEvent(new BomiItemDeletedEvent(itemId, findUnusedImageUrls(imageUrls)));
        }
        return new BomiItemDeleteResponse(redressedCount, revokedOwnerCount);
    }

    /**
     * 조건을 저장하고 이미 달성한 회원에게 소급 지급한다. 같은 요청을 다시 보내면 소급을 다시 실행한다. 기준을 높여도 이미 받은 아이템은 회수하지 않는다. 아이템 행을 잠가 같은 아이템의 부여·회수와
     * 동시에 실행되지 않게 한다.
     */
    @Transactional
    public SaveBomiUnlockConditionResponse saveUnlockCondition(Long itemId, SaveBomiUnlockConditionRequest request) {
        BomiItem item = bomiItemRepository.findByIdForUpdate(itemId)
                .orElseThrow(() -> itemNotFound(itemId));
        if (item.isBasic() || item.getSlot() == BomiSlot.BODY) {
            throw invalid("기본 아이템과 맨몸(BODY)에는 해금 조건을 둘 수 없습니다")
                    .addContext("itemId", itemId);
        }
        int threshold = toThreshold(request);
        BomiItemUnlockCondition condition = bomiItemUnlockConditionRepository.findByItemId(itemId)
                .orElseGet(() -> BomiItemUnlockCondition.builder()
                        .itemId(itemId)
                        .type(request.type())
                        .threshold(threshold)
                        .build());
        condition.change(request.type(), threshold);
        bomiItemUnlockConditionRepository.save(condition);
        return new SaveBomiUnlockConditionResponse(bomiUnlockBackfillService.backfill(item, condition));
    }

    private int toThreshold(SaveBomiUnlockConditionRequest request) {
        if (request.type() == BomiUnlockType.SECRET) {
            return 0;
        }
        if (request.threshold() < 1) {
            throw invalid("비공개(SECRET)가 아닌 조건의 기준값은 1 이상이어야 합니다")
                    .addContext("threshold", request.threshold());
        }
        return request.threshold();
    }

    @Transactional
    public void deleteUnlockCondition(Long itemId) {
        bomiItemRepository.findByIdForUpdate(itemId)
                .orElseThrow(() -> itemNotFound(itemId));
        bomiItemUnlockConditionRepository.deleteByItemId(itemId);
    }

    // 다른 아이템이 같은 이미지를 쓰고 있으면 지우지 않는다
    private List<String> findUnusedImageUrls(List<String> imageUrls) {
        if (imageUrls.isEmpty()) {
            return imageUrls;
        }
        Set<String> usedUrls = bomiItemImageRepository.findAllByImageUrlIn(imageUrls)
                .stream()
                .map(BomiItemImage::getImageUrl)
                .collect(Collectors.toSet());
        return imageUrls.stream()
                .filter(imageUrl -> !usedUrls.contains(imageUrl))
                .toList();
    }

    private CIllegalArgumentException itemNotFound(Long itemId) {
        return new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                .addContext(ErrorContextKeys.ENTITY_TYPE, "bomiItem")
                .addContext("itemId", itemId);
    }

    private CIllegalArgumentException invalid(String reason) {
        return new CIllegalArgumentException(ErrorDetail.INVALID_INPUT_VALUE)
                .addContext(ErrorContextKeys.REASON, reason);
    }
}
