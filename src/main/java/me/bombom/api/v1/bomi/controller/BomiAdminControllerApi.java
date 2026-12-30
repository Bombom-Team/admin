package me.bombom.api.v1.bomi.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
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
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Bomi", description = "봄이 아이템 추가·부여·회수 API")
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "인증 실패 (로그인 필요)", content = @Content),
        @ApiResponse(responseCode = "403", description = "권한 없음", content = @Content)
})
public interface BomiAdminControllerApi {

    @Operation(summary = "봄이 아이템 목록 조회", description = """
            전체 아이템(비공개 포함)과 STANDING 대표 이미지·레이어 이미지(images), 보유자 수, 공개 여부, 표시 순서를 조회합니다.
            슬롯(HAIR, FACE, TOP, BOTTOM, SHOES, HEAD, NECK, BACK, BODY 순) → 표시 순서 → id 순으로 정렬합니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "목록 조회 성공")
    })
    List<BomiItemResponse> getItems();

    @Operation(summary = "봄이 아이템 이미지 업로드", description = """
            아이템 추가 전에 레이어 이미지를 올립니다. multipart/form-data로 slot과 images(1~4개)를 보냅니다.
            이미지는 900×1230 AVIF, 파일당 1MB 이하여야 하고, 하나라도 맞지 않으면 아무것도 올리지 않습니다.
            서버는 리사이즈하지 않고 그대로 올립니다. 응답 URL은 요청한 파일 순서이고, 아이템 추가의 layers[].imageUrl로 씁니다.
            아이템 추가에 쓰이지 않은 이미지는 하루 뒤 자동으로 지워집니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "업로드 성공"),
            @ApiResponse(responseCode = "400", description = "BODY 슬롯, 이미지 개수, 900×1230 AVIF가 아닌 이미지", content = @Content),
            @ApiResponse(responseCode = "500", description = "이미지 업로드 실패", content = @Content)
    })
    BomiImageUploadResponse uploadItemImages(
            @Parameter(description = "착용 슬롯(이미지 파일 이름에 쓰인다). BODY 불가") @RequestParam("slot") BomiSlot slot,
            @RequestPart("images") List<MultipartFile> images
    );

    @Operation(summary = "봄이 아이템 추가", description = """
            이미지 업로드 API로 올린 이미지 URL로 아이템을 추가합니다.
            규칙: BODY 슬롯 불가, 레이어 1~4개, 한 아이템 안 zIndex·imageUrl 중복 불가, BLINK는 FACE에서만, BASE 1개 이상,
            imageUrl은 봄이 버킷 items/ 이미지여야 합니다.
            추가한 아이템은 바로 공개되고, 그 슬롯의 맨 뒤 표시 순서를 받습니다. 응답은 목록 조회와 같은 형식입니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "추가 성공"),
            @ApiResponse(responseCode = "400", description = "잘못된 요청 값, 규칙 위반, 봄이 버킷이 아닌 이미지 URL", content = @Content),
            @ApiResponse(responseCode = "500", description = "이미지 상태 변경 실패", content = @Content)
    })
    BomiItemResponse createItem(@Valid @RequestBody CreateBomiItemRequest request);

    @Operation(summary = "봄이 아이템 순서 변경", description = """
            한 슬롯의 아이템 표시 순서를 itemIds 순서대로 1부터 다시 매깁니다.
            itemIds에는 그 슬롯의 모든 아이템(비공개 포함)이 빠짐·중복 없이 있어야 합니다. 맨몸(BODY)은 불가합니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "변경 성공"),
            @ApiResponse(responseCode = "400", description = "BODY 슬롯, 슬롯의 아이템 목록과 다른 itemIds", content = @Content)
    })
    void reorderItems(@Valid @RequestBody BomiItemOrderRequest request);

    @Operation(summary = "봄이 아이템 이름 수정", description = "앞뒤 공백을 뺀 1~50자로 이름을 바꿉니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "수정 성공"),
            @ApiResponse(responseCode = "400", description = "빈 이름 또는 50자 초과", content = @Content),
            @ApiResponse(responseCode = "404", description = "존재하지 않는 아이템", content = @Content)
    })
    void renameItem(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId,
            @Valid @RequestBody RenameBomiItemRequest request
    );

    @Operation(summary = "아이템 착용 인원 조회", description = "이 아이템을 지금 입고 있는 회원 수를 조회합니다. 맨몸(BODY)은 0입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "404", description = "존재하지 않는 아이템", content = @Content)
    })
    BomiItemWearerCountResponse getWearerCount(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId
    );

    @Operation(summary = "아이템 공개 여부 변경", description = """
            비공개로 바꾸면 회원 꾸미기 목록에서 빠지고, 입고 있던 회원을 갈아입힙니다.
            필수 슬롯은 그 슬롯의 기본 아이템으로, 선택 슬롯은 비웁니다. 보유는 그대로 둡니다.
            기본 아이템과 맨몸(BODY)은 비공개로 바꿀 수 없습니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "변경 성공"),
            @ApiResponse(responseCode = "400", description = "기본 아이템·맨몸을 비공개로 변경, 잘못된 요청 값", content = @Content),
            @ApiResponse(responseCode = "404", description = "존재하지 않는 아이템", content = @Content)
    })
    BomiItemVisibilityResponse changeVisibility(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId,
            @Valid @RequestBody ChangeBomiItemVisibilityRequest request
    );

    @Operation(summary = "아이템 기본·특별 여부 변경", description = """
            기본으로 바꾸면 모든 회원이 갖게 됩니다. 남아 있는 보유 기록은 지우지 않습니다.
            특별로 바꾸면 보유 기록 없이 입고 있던 회원을 갈아입힙니다. 필수 슬롯은 그 슬롯의 기본 아이템으로, 선택 슬롯은 비웁니다.
            꾸민 적 없는 회원에게 보여 주는 기본 아이템(isDefault)은 특별로 바꿀 수 없고, 맨몸(BODY)은 바꿀 수 없습니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "변경 성공"),
            @ApiResponse(responseCode = "400", description = "기본 아이템을 특별로 변경, 맨몸 변경, 잘못된 요청 값", content = @Content),
            @ApiResponse(responseCode = "404", description = "존재하지 않는 아이템", content = @Content)
    })
    BomiItemBasicResponse changeBasic(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId,
            @Valid @RequestBody ChangeBomiItemBasicRequest request
    );

    @Operation(summary = "아이템 삭제", description = """
            아이템을 삭제합니다. 입고 있던 회원을 갈아입히고(필수 슬롯은 기본 아이템, 선택 슬롯은 비움) 보유 기록도 함께 지웁니다.
            PROD에서는 어드민에서 올린 이미지에 S3 삭제 태그를 붙여 Lifecycle 규칙이 지우게 합니다. DEV에서는 S3를 건드리지 않습니다.
            기본 아이템(isDefault)과 맨몸(BODY)은 삭제할 수 없습니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "삭제 성공"),
            @ApiResponse(responseCode = "400", description = "기본 아이템·맨몸 삭제", content = @Content),
            @ApiResponse(responseCode = "404", description = "존재하지 않는 아이템", content = @Content)
    })
    BomiItemDeleteResponse deleteItem(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId
    );

    @Operation(summary = "아이템 해금 조건 저장", description = """
            특별 아이템의 해금 조건을 저장하고, 조건을 이미 달성한 회원에게 소급 지급합니다.
            같은 요청을 다시 보내면 소급을 다시 실행합니다. 기준을 높여도 이미 받은 아이템은 회수하지 않습니다.
            비공개 아이템은 조건만 저장하고 지급하지 않습니다. 공개한 뒤 다시 저장하면 소급합니다.
            기본 아이템과 맨몸(BODY)에는 조건을 둘 수 없습니다.
            비공개(SECRET) 조건의 기준값은 무시하고 0으로 저장합니다. 그 밖의 조건은 기준값이 1 이상이어야 합니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "저장 성공. 이번에 새로 지급한 회원 수를 준다"),
            @ApiResponse(responseCode = "400", description = "기본 아이템·맨몸이거나 요청 값이 잘못됨", content = @Content),
            @ApiResponse(responseCode = "404", description = "존재하지 않는 아이템", content = @Content)
    })
    SaveBomiUnlockConditionResponse saveUnlockCondition(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId,
            @Valid @RequestBody SaveBomiUnlockConditionRequest request
    );

    @Operation(summary = "아이템 해금 조건 삭제", description = """
            해금 조건을 지웁니다. 이미 받은 회원은 계속 가지고, 받지 못한 회원에게는 다시 보이지 않습니다.
            조건이 없어도 성공합니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "삭제 성공"),
            @ApiResponse(responseCode = "404", description = "존재하지 않는 아이템", content = @Content)
    })
    void deleteUnlockCondition(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId
    );

    @Operation(summary = "아이템 보유자 목록 조회", description = "아이템을 부여받은 회원을 부여일 최신순으로 조회합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "보유자 조회 성공"),
            @ApiResponse(responseCode = "404", description = "존재하지 않는 아이템", content = @Content)
    })
    @Parameters({
            @Parameter(name = "page", in = ParameterIn.QUERY, description = "페이지 번호(0부터)",
                    schema = @Schema(type = "integer", defaultValue = "0")),
            @Parameter(name = "size", in = ParameterIn.QUERY, description = "페이지 크기",
                    schema = @Schema(type = "integer", defaultValue = "20"))
    })
    Page<BomiItemOwnerResponse> getItemOwners(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId,
            @Parameter(hidden = true) Pageable pageable
    );

    @Operation(summary = "아이템 부여", description = """
            여러 회원에게 아이템을 한 번에 부여합니다. (최대 100명)
            이미 가진 회원은 건너뛰고, 존재하지 않거나 탈퇴한 회원이 섞이면 아무에게도 부여하지 않습니다.
            모든 회원이 가진 기본 아이템은 부여할 수 없습니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "부여 성공"),
            @ApiResponse(responseCode = "400", description = "잘못된 요청 값, 기본 아이템, 존재하지 않는 회원", content = @Content),
            @ApiResponse(responseCode = "404", description = "존재하지 않는 아이템", content = @Content)
    })
    GrantBomiItemResponse grantItem(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId,
            @Valid @RequestBody GrantBomiItemRequest request
    );

    @Operation(summary = "부여 대상 회원 목록 조회", description = """
            회원마다 가입일, 월간 랭킹 메달 수, 최고 연속읽기 배지, 올해 읽은 수를 함께 보여 줍니다.
            sort로 고른 지표의 내림차순(JOINED_AT은 가입일 오래된 순, 같으면 회원 id 순)으로 정렬하고, name으로 닉네임을 검색합니다.
            itemId를 주면 그 아이템의 보유 여부(owned)를 함께 줍니다. 페이지 크기는 최대 100입니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "회원 목록 조회 성공"),
            @ApiResponse(responseCode = "400", description = "잘못된 정렬 값", content = @Content)
    })
    @Parameters({
            @Parameter(name = "page", in = ParameterIn.QUERY, description = "페이지 번호(0부터)",
                    schema = @Schema(type = "integer", defaultValue = "0")),
            @Parameter(name = "size", in = ParameterIn.QUERY, description = "페이지 크기(최대 100)",
                    schema = @Schema(type = "integer", defaultValue = "20"))
    })
    Page<BomiMemberMetricResponse> getMembers(
            @ParameterObject BomiMembersRequest request,
            @Parameter(hidden = true) Pageable pageable
    );

    @Operation(summary = "아이템 회수", description = """
            회원에게서 아이템을 회수합니다. 착용 중이면 필수 슬롯은 그 슬롯의 기본 아이템으로 갈아입히고, 선택 슬롯은 비웁니다.
            보유하지 않은 회원이어도 성공합니다. 기본 아이템은 회수할 수 없습니다.
            """)
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "회수 성공"),
            @ApiResponse(responseCode = "400", description = "기본 아이템", content = @Content),
            @ApiResponse(responseCode = "404", description = "존재하지 않는 아이템", content = @Content)
    })
    void revokeItem(
            @PathVariable @Positive(message = "itemId는 1 이상의 값이어야 합니다.") Long itemId,
            @PathVariable @Positive(message = "memberId는 1 이상의 값이어야 합니다.") Long memberId
    );
}
