package me.bombom.api.v1.bomi.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import me.bombom.api.v1.bomi.dto.request.BomiItemOrderRequest;
import me.bombom.api.v1.bomi.dto.request.BomiMembersRequest;
import me.bombom.api.v1.bomi.dto.request.ChangeBomiItemBasicRequest;
import me.bombom.api.v1.bomi.dto.request.ChangeBomiItemVisibilityRequest;
import me.bombom.api.v1.bomi.dto.request.CreateBomiItemRequest;
import me.bombom.api.v1.bomi.dto.request.GrantBomiItemRequest;
import me.bombom.api.v1.bomi.dto.request.RenameBomiItemRequest;
import me.bombom.api.v1.bomi.dto.request.SaveBomiUnlockConditionRequest;
import me.bombom.api.v1.bomi.dto.response.BomiImageUploadResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemOwnerResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemBasicResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemDeleteResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemVisibilityResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemWearerCountResponse;
import me.bombom.api.v1.bomi.dto.response.BomiMemberMetricResponse;
import me.bombom.api.v1.bomi.dto.response.GrantBomiItemResponse;
import me.bombom.api.v1.bomi.dto.response.SaveBomiUnlockConditionResponse;
import me.bombom.api.v1.bomi.service.BomiAdminService;
import me.bombom.api.v1.bomi.service.BomiItemAdminService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/api/v1/bomi")
public class BomiAdminController implements BomiAdminControllerApi {

    private final BomiAdminService bomiAdminService;
    private final BomiItemAdminService bomiItemAdminService;

    @Override
    @GetMapping("/items")
    public List<BomiItemResponse> getItems() {
        return bomiAdminService.getItems();
    }

    /**
     * images 파트가 없으면 스프링이 500으로 처리하므로, 빈 목록으로 받아 서비스의 개수 검증(400)으로 넘긴다.
     */
    @Override
    @PostMapping(value = "/items/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public BomiImageUploadResponse uploadItemImages(
            @RequestParam("slot") BomiSlot slot,
            @RequestPart(value = "images", required = false) List<MultipartFile> images
    ) {
        return bomiItemAdminService.uploadImages(slot, images);
    }

    @Override
    @PostMapping("/items")
    @ResponseStatus(HttpStatus.CREATED)
    public BomiItemResponse createItem(@Valid @RequestBody CreateBomiItemRequest request) {
        return bomiItemAdminService.createItem(request);
    }

    @Override
    @PutMapping("/items/order")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reorderItems(@Valid @RequestBody BomiItemOrderRequest request) {
        bomiItemAdminService.reorderItems(request);
    }

    @Override
    @PatchMapping("/items/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void renameItem(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId,
            @Valid @RequestBody RenameBomiItemRequest request
    ) {
        bomiItemAdminService.renameItem(itemId, request);
    }

    @Override
    @GetMapping("/items/{itemId}/wearers/count")
    public BomiItemWearerCountResponse getWearerCount(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId
    ) {
        return bomiItemAdminService.getWearerCount(itemId);
    }

    @Override
    @PatchMapping("/items/{itemId}/visibility")
    public BomiItemVisibilityResponse changeVisibility(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId,
            @Valid @RequestBody ChangeBomiItemVisibilityRequest request
    ) {
        return bomiItemAdminService.changeVisibility(itemId, request);
    }

    @Override
    @PatchMapping("/items/{itemId}/basic")
    public BomiItemBasicResponse changeBasic(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId,
            @Valid @RequestBody ChangeBomiItemBasicRequest request
    ) {
        return bomiItemAdminService.changeBasic(itemId, request);
    }

    @Override
    @DeleteMapping("/items/{itemId}")
    public BomiItemDeleteResponse deleteItem(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId
    ) {
        return bomiItemAdminService.deleteItem(itemId);
    }

    @Override
    @PutMapping("/items/{itemId}/unlock-condition")
    public SaveBomiUnlockConditionResponse saveUnlockCondition(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId,
            @Valid @RequestBody SaveBomiUnlockConditionRequest request
    ) {
        return bomiItemAdminService.saveUnlockCondition(itemId, request);
    }

    @Override
    @DeleteMapping("/items/{itemId}/unlock-condition")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteUnlockCondition(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId
    ) {
        bomiItemAdminService.deleteUnlockCondition(itemId);
    }

    @Override
    @GetMapping("/items/{itemId}/owners")
    public Page<BomiItemOwnerResponse> getItemOwners(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return bomiAdminService.getItemOwners(itemId, pageable);
    }

    @Override
    @PostMapping("/items/{itemId}/owners")
    public GrantBomiItemResponse grantItem(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId,
            @Valid @RequestBody GrantBomiItemRequest request
    ) {
        return bomiAdminService.grantItem(itemId, request);
    }

    @Override
    @GetMapping("/members")
    public Page<BomiMemberMetricResponse> getMembers(
            @ModelAttribute BomiMembersRequest request,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return bomiAdminService.getMembers(request, pageable);
    }

    @Override
    @DeleteMapping("/items/{itemId}/owners/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeItem(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId,
            @PathVariable @Positive(message = "memberId는 1 이상의 값이어야 합니다.") Long memberId
    ) {
        bomiAdminService.revokeItem(itemId, memberId);
    }
}
