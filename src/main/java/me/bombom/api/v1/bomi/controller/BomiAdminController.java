package me.bombom.api.v1.bomi.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import lombok.RequiredArgsConstructor;
import me.bombom.api.v1.bomi.dto.request.BomiMembersRequest;
import me.bombom.api.v1.bomi.dto.request.GrantBomiItemRequest;
import me.bombom.api.v1.bomi.dto.response.BomiItemOwnerResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemResponse;
import me.bombom.api.v1.bomi.dto.response.BomiMemberMetricResponse;
import me.bombom.api.v1.bomi.dto.response.GrantBomiItemResponse;
import me.bombom.api.v1.bomi.service.BomiAdminService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/api/v1/bomi")
public class BomiAdminController implements BomiAdminControllerApi {

    private final BomiAdminService bomiAdminService;

    @Override
    @GetMapping("/items")
    public List<BomiItemResponse> getItems() {
        return bomiAdminService.getItems();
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
