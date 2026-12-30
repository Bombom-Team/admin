package me.bombom.api.v1.bomi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import me.bombom.api.v1.bomi.domain.BomiImageRole;
import me.bombom.api.v1.bomi.domain.BomiMemberSort;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import me.bombom.api.v1.bomi.domain.BomiUnlockType;
import me.bombom.api.v1.bomi.dto.request.SaveBomiUnlockConditionRequest;
import me.bombom.api.v1.bomi.dto.response.SaveBomiUnlockConditionResponse;
import me.bombom.api.v1.bomi.dto.request.BomiItemOrderRequest;
import me.bombom.api.v1.bomi.dto.request.BomiMembersRequest;
import me.bombom.api.v1.bomi.dto.request.ChangeBomiItemBasicRequest;
import me.bombom.api.v1.bomi.dto.request.ChangeBomiItemVisibilityRequest;
import me.bombom.api.v1.bomi.dto.request.CreateBomiItemRequest;
import me.bombom.api.v1.bomi.dto.request.GrantBomiItemRequest;
import me.bombom.api.v1.bomi.dto.request.RenameBomiItemRequest;
import me.bombom.api.v1.bomi.dto.response.BomiImageUploadResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemBasicResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemDeleteResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemVisibilityResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemWearerCountResponse;
import me.bombom.api.v1.bomi.dto.response.GrantBomiItemResponse;
import me.bombom.api.v1.bomi.service.BomiAdminService;
import me.bombom.api.v1.bomi.service.BomiItemAdminService;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.common.support.ControllerTestSupport;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest(controllers = BomiAdminController.class)
class BomiAdminControllerTest extends ControllerTestSupport {

    private static final String ITEMS_URL = "https://bombom-bomi.s3.ap-northeast-2.amazonaws.com/items/";

    @MockitoBean
    private BomiAdminService bomiAdminService;

    @MockitoBean
    private BomiItemAdminService bomiItemAdminService;

    @Test
    void 아이템_목록_조회() throws Exception {
        // given
        given(bomiAdminService.getItems()).willReturn(List.of(new BomiItemResponse(
                8L,
                "VIP 머리띠",
                BomiSlot.HEAD,
                false,
                false,
                false,
                2,
                List.of("headband.avif"),
                List.of(
                        new BomiItemResponse.Image("headband.avif", 80, BomiImageRole.BASE),
                        new BomiItemResponse.Image("headband-blink.avif", 81, BomiImageRole.BLINK)
                ),
                3L,
                new BomiItemResponse.UnlockCondition(BomiUnlockType.STREAK_DAYS, 30)
        )));

        // when & then
        mockMvc.perform(get("/admin/api/v1/bomi/items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(8L))
                .andExpect(jsonPath("$[0].slot").value("HEAD"))
                .andExpect(jsonPath("$[0].isBasic").value(false))
                .andExpect(jsonPath("$[0].isVisible").value(false))
                .andExpect(jsonPath("$[0].displayOrder").value(2))
                .andExpect(jsonPath("$[0].previewImageUrls[0]").value("headband.avif"))
                .andExpect(jsonPath("$[0].images[1].imageUrl").value("headband-blink.avif"))
                .andExpect(jsonPath("$[0].images[1].zIndex").value(81))
                .andExpect(jsonPath("$[0].images[1].role").value("BLINK"))
                .andExpect(jsonPath("$[0].unlockCondition.type").value("STREAK_DAYS"))
                .andExpect(jsonPath("$[0].unlockCondition.threshold").value(30))
                .andExpect(jsonPath("$[0].ownerCount").value(3));
    }

    @Test
    void 보유자_목록_조회_페이지_파라미터_바인딩() throws Exception {
        // given
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        given(bomiAdminService.getItemOwners(eq(8L), any(Pageable.class))).willReturn(Page.empty());

        // when
        mockMvc.perform(get("/admin/api/v1/bomi/items/8/owners")
                        .param("page", "2")
                        .param("size", "10"))
                .andExpect(status().isOk());

        // then
        verify(bomiAdminService).getItemOwners(eq(8L), captor.capture());
        assertThat(captor.getValue().getPageNumber()).isEqualTo(2);
        assertThat(captor.getValue().getPageSize()).isEqualTo(10);
    }

    @Test
    void 부여_성공() throws Exception {
        // given
        given(bomiAdminService.grantItem(eq(8L), any(GrantBomiItemRequest.class)))
                .willReturn(new GrantBomiItemResponse(2, 1));

        // when & then
        mockMvc.perform(post("/admin/api/v1/bomi/items/8/owners")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("memberIds", List.of(1, 2, 3)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grantedCount").value(2))
                .andExpect(jsonPath("$.skippedCount").value(1));
    }

    @Test
    void 부여_요청의_회원_목록이_비면_400() throws Exception {
        // when & then
        mockMvc.perform(post("/admin/api/v1/bomi/items/8/owners")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("memberIds", List.of()))))
                .andExpect(status().isBadRequest());
        verify(bomiAdminService, never()).grantItem(any(), any());
    }

    @Test
    void 부여_요청이_100명을_넘으면_400() throws Exception {
        // given
        List<Long> memberIds = LongStream.rangeClosed(1, 101)
                .boxed()
                .toList();

        // when & then
        mockMvc.perform(post("/admin/api/v1/bomi/items/8/owners")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("memberIds", memberIds))))
                .andExpect(status().isBadRequest());
        verify(bomiAdminService, never()).grantItem(any(), any());
    }

    @Test
    void 회원_목록_조회_정렬_검색_아이템_바인딩() throws Exception {
        // given
        ArgumentCaptor<BomiMembersRequest> captor = ArgumentCaptor.forClass(BomiMembersRequest.class);
        given(bomiAdminService.getMembers(any(BomiMembersRequest.class), any(Pageable.class))).willReturn(Page.empty());

        // when
        mockMvc.perform(get("/admin/api/v1/bomi/members")
                        .param("sort", "BEST_STREAK")
                        .param("name", "봄봄")
                        .param("itemId", "8"))
                .andExpect(status().isOk());

        // then
        verify(bomiAdminService).getMembers(captor.capture(), any(Pageable.class));
        assertThat(captor.getValue().sort()).isEqualTo(BomiMemberSort.BEST_STREAK);
        assertThat(captor.getValue().name()).isEqualTo("봄봄");
        assertThat(captor.getValue().itemId()).isEqualTo(8L);
    }

    @Test
    void 회원_목록의_정렬_값이_잘못되면_400() throws Exception {
        // when & then
        mockMvc.perform(get("/admin/api/v1/bomi/members").param("sort", "NICKNAME"))
                .andExpect(status().isBadRequest());
        verify(bomiAdminService, never()).getMembers(any(), any());
    }

    @Test
    void 회수_성공은_204() throws Exception {
        // when & then
        mockMvc.perform(delete("/admin/api/v1/bomi/items/8/owners/3"))
                .andExpect(status().isNoContent());
        verify(bomiAdminService).revokeItem(8L, 3L);
    }

    @Test
    void 이미지_업로드는_slot과_images_파트를_받아_201로_URL을_준다() throws Exception {
        // given
        given(bomiItemAdminService.uploadImages(eq(BomiSlot.FACE), anyList()))
                .willReturn(new BomiImageUploadResponse(List.of(ITEMS_URL + "face-a.avif", ITEMS_URL + "face-b.avif")));

        // when & then
        mockMvc.perform(multipart("/admin/api/v1/bomi/items/images")
                        .file(imagePart("face.avif"))
                        .file(imagePart("face-blink.avif"))
                        .param("slot", "FACE")
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.imageUrls[0]").value(ITEMS_URL + "face-a.avif"))
                .andExpect(jsonPath("$.imageUrls[1]").value(ITEMS_URL + "face-b.avif"));
        verify(bomiItemAdminService).uploadImages(eq(BomiSlot.FACE), argThat(images -> images.size() == 2));
    }

    @Test
    void 이미지_업로드에_images_파트가_없으면_빈_목록_대신_null로_서비스에_넘긴다() throws Exception {
        // when
        mockMvc.perform(multipart("/admin/api/v1/bomi/items/images")
                .param("slot", "TOP")
                .with(csrf()));

        // then
        verify(bomiItemAdminService).uploadImages(eq(BomiSlot.TOP), isNull());
    }

    @Test
    void 이미지_업로드의_slot이_없거나_잘못되면_400() throws Exception {
        // when & then
        mockMvc.perform(multipart("/admin/api/v1/bomi/items/images")
                        .file(imagePart("top.avif"))
                        .with(csrf()))
                .andExpect(status().isBadRequest());
        mockMvc.perform(multipart("/admin/api/v1/bomi/items/images")
                        .file(imagePart("top.avif"))
                        .param("slot", "CAPE")
                        .with(csrf()))
                .andExpect(status().isBadRequest());
        verify(bomiItemAdminService, never()).uploadImages(any(), any());
    }

    @Test
    void 아이템_추가는_JSON을_받아_201로_응답한다() throws Exception {
        // given
        ArgumentCaptor<CreateBomiItemRequest> captor = ArgumentCaptor.forClass(CreateBomiItemRequest.class);
        given(bomiItemAdminService.createItem(any(CreateBomiItemRequest.class)))
                .willReturn(new BomiItemResponse(
                        21L,
                        "웃는 얼굴",
                        BomiSlot.FACE,
                        true,
                        false,
                        true,
                        4,
                        List.of(ITEMS_URL + "face-a.avif"),
                        List.of(new BomiItemResponse.Image(ITEMS_URL + "face-a.avif", 60, BomiImageRole.BASE)),
                        0L,
                        null
                ));
        Map<String, Object> request = Map.of(
                "name", "웃는 얼굴",
                "slot", "FACE",
                "isBasic", true,
                "layers", List.of(
                        Map.of("imageUrl", ITEMS_URL + "face-a.avif", "zIndex", 60, "role", "BASE"),
                        Map.of("imageUrl", ITEMS_URL + "face-b.avif", "zIndex", 61, "role", "BLINK")
                )
        );

        // when
        mockMvc.perform(post("/admin/api/v1/bomi/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(21L))
                .andExpect(jsonPath("$.slot").value("FACE"))
                .andExpect(jsonPath("$.isVisible").value(true))
                .andExpect(jsonPath("$.displayOrder").value(4))
                .andExpect(jsonPath("$.previewImageUrls[0]").value(ITEMS_URL + "face-a.avif"))
                .andExpect(jsonPath("$.images[0].zIndex").value(60));

        // then
        verify(bomiItemAdminService).createItem(captor.capture());
        CreateBomiItemRequest captured = captor.getValue();
        assertThat(captured.name()).isEqualTo("웃는 얼굴");
        assertThat(captured.slot()).isEqualTo(BomiSlot.FACE);
        assertThat(captured.isBasic()).isTrue();
        assertThat(captured.layers())
                .extracting(CreateBomiItemRequest.Layer::imageUrl, CreateBomiItemRequest.Layer::zIndex, CreateBomiItemRequest.Layer::role)
                .containsExactly(
                        tuple(ITEMS_URL + "face-a.avif", 60, BomiImageRole.BASE),
                        tuple(ITEMS_URL + "face-b.avif", 61, BomiImageRole.BLINK)
                );
    }

    @Test
    void 아이템_추가_요청의_이름이_비면_400() throws Exception {
        assertCreateBadRequest(Map.of(
                "name", " ",
                "slot", "HEAD",
                "isBasic", false,
                "layers", List.of(Map.of("imageUrl", ITEMS_URL + "crown.avif", "zIndex", 80, "role", "BASE"))
        ));
    }

    @Test
    void 아이템_추가_요청의_imageUrl이_없으면_400() throws Exception {
        assertCreateBadRequest(Map.of(
                "name", "왕관",
                "slot", "HEAD",
                "isBasic", false,
                "layers", List.of(Map.of("zIndex", 80, "role", "BASE"))
        ));
    }

    @Test
    void 아이템_추가_요청의_레이어가_4개를_넘으면_400() throws Exception {
        List<Map<String, Object>> layers = IntStream.rangeClosed(1, 5)
                .mapToObj(index -> Map.<String, Object>of(
                        "imageUrl", ITEMS_URL + "top-" + index + ".avif",
                        "zIndex", 30 + index,
                        "role", "BASE"
                ))
                .toList();
        assertCreateBadRequest(Map.of("name", "겹겹 상의", "slot", "TOP", "isBasic", true, "layers", layers));
    }

    @Test
    void 아이템_추가_요청의_슬롯_값이_잘못되면_400() throws Exception {
        assertCreateBadRequest(Map.of(
                "name", "망토",
                "slot", "CAPE",
                "isBasic", false,
                "layers", List.of(Map.of("imageUrl", ITEMS_URL + "cape.avif", "zIndex", 45, "role", "BASE"))
        ));
    }

    @Test
    void 이름_수정은_204를_준다() throws Exception {
        // when & then
        mockMvc.perform(patch("/admin/api/v1/bomi/items/8")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "금메달"))))
                .andExpect(status().isNoContent());
        verify(bomiItemAdminService).renameItem(eq(8L), argThat(request -> request.name().equals("금메달")));
    }

    @Test
    void 이름_수정_요청의_이름이_비면_400() throws Exception {
        // when & then
        mockMvc.perform(patch("/admin/api/v1/bomi/items/8")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", " "))))
                .andExpect(status().isBadRequest());
        verify(bomiItemAdminService, never()).renameItem(any(), any());
    }

    @Test
    void 이름_수정_대상_아이템이_없으면_404() throws Exception {
        // given
        willThrow(new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND))
                .given(bomiItemAdminService).renameItem(eq(999L), any(RenameBomiItemRequest.class));

        // when & then
        mockMvc.perform(patch("/admin/api/v1/bomi/items/999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("name", "금메달"))))
                .andExpect(status().isNotFound());
    }

    @Test
    void 착용_인원_조회는_200으로_인원을_준다() throws Exception {
        // given
        given(bomiItemAdminService.getWearerCount(8L)).willReturn(new BomiItemWearerCountResponse(12));

        // when & then
        mockMvc.perform(get("/admin/api/v1/bomi/items/8/wearers/count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.wearerCount").value(12));
    }

    @Test
    void 착용_인원_조회_대상_아이템이_없으면_404() throws Exception {
        // given
        given(bomiItemAdminService.getWearerCount(999L)).willThrow(new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND));

        // when & then
        mockMvc.perform(get("/admin/api/v1/bomi/items/999/wearers/count"))
                .andExpect(status().isNotFound());
    }

    @Test
    void 공개_여부_변경은_200으로_공개_여부와_갈아입힌_인원을_준다() throws Exception {
        // given
        given(bomiItemAdminService.changeVisibility(eq(8L), any(ChangeBomiItemVisibilityRequest.class)))
                .willReturn(new BomiItemVisibilityResponse(false, 5));

        // when & then
        mockMvc.perform(patch("/admin/api/v1/bomi/items/8/visibility")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("isVisible", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isVisible").value(false))
                .andExpect(jsonPath("$.redressedCount").value(5));
        verify(bomiItemAdminService).changeVisibility(eq(8L), argThat(request -> !request.isVisible()));
    }

    @Test
    void 공개_여부_변경_요청에_isVisible이_없으면_400() throws Exception {
        // when & then
        mockMvc.perform(patch("/admin/api/v1/bomi/items/8/visibility")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        verify(bomiItemAdminService, never()).changeVisibility(any(), any());
    }

    @Test
    void 기본_아이템을_비공개로_바꾸면_400() throws Exception {
        // given
        given(bomiItemAdminService.changeVisibility(eq(1L), any(ChangeBomiItemVisibilityRequest.class)))
                .willThrow(new CIllegalArgumentException(ErrorDetail.INVALID_INPUT_VALUE));

        // when & then
        mockMvc.perform(patch("/admin/api/v1/bomi/items/1/visibility")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("isVisible", false))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 기본_특별_여부_변경은_200으로_바뀐_값과_갈아입힌_인원을_준다() throws Exception {
        // given
        given(bomiItemAdminService.changeBasic(eq(8L), any(ChangeBomiItemBasicRequest.class)))
                .willReturn(new BomiItemBasicResponse(false, 3));

        // when & then
        mockMvc.perform(patch("/admin/api/v1/bomi/items/8/basic")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("isBasic", false))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isBasic").value(false))
                .andExpect(jsonPath("$.redressedCount").value(3));
        verify(bomiItemAdminService).changeBasic(eq(8L), argThat(request -> !request.isBasic()));
    }

    @Test
    void 기본_특별_여부_변경_요청에_isBasic이_없으면_400() throws Exception {
        // when & then
        mockMvc.perform(patch("/admin/api/v1/bomi/items/8/basic")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        verify(bomiItemAdminService, never()).changeBasic(any(), any());
    }

    @Test
    void 해금_조건_저장은_200으로_새로_지급한_인원을_준다() throws Exception {
        // given
        given(bomiItemAdminService.saveUnlockCondition(eq(8L), any(SaveBomiUnlockConditionRequest.class)))
                .willReturn(new SaveBomiUnlockConditionResponse(4));

        // when & then
        mockMvc.perform(put("/admin/api/v1/bomi/items/8/unlock-condition")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("type", "CHALLENGE_COMPLETE", "threshold", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grantedCount").value(4));
        verify(bomiItemAdminService).saveUnlockCondition(eq(8L), argThat(request ->
                request.type() == BomiUnlockType.CHALLENGE_COMPLETE && request.threshold() == 1));
    }

    @Test
    void 해금_조건_기준값이_1보다_작으면_400() throws Exception {
        // when & then
        mockMvc.perform(put("/admin/api/v1/bomi/items/8/unlock-condition")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("type", "STREAK_DAYS", "threshold", 0))))
                .andExpect(status().isBadRequest());
        verify(bomiItemAdminService, never()).saveUnlockCondition(any(), any());
    }

    @Test
    void 해금_조건_종류가_없으면_400() throws Exception {
        // when & then
        mockMvc.perform(put("/admin/api/v1/bomi/items/8/unlock-condition")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("threshold", 1))))
                .andExpect(status().isBadRequest());
        verify(bomiItemAdminService, never()).saveUnlockCondition(any(), any());
    }

    @Test
    void 해금_조건_삭제는_204() throws Exception {
        // when & then
        mockMvc.perform(delete("/admin/api/v1/bomi/items/8/unlock-condition"))
                .andExpect(status().isNoContent());
        verify(bomiItemAdminService).deleteUnlockCondition(8L);
    }

    @Test
    void 아이템_삭제는_200으로_갈아입힌_인원과_지운_보유_수를_준다() throws Exception {
        // given
        given(bomiItemAdminService.deleteItem(8L)).willReturn(new BomiItemDeleteResponse(2, 5));

        // when & then
        mockMvc.perform(delete("/admin/api/v1/bomi/items/8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.redressedCount").value(2))
                .andExpect(jsonPath("$.revokedOwnerCount").value(5));
    }

    @Test
    void 기본_아이템을_삭제하면_400() throws Exception {
        // given
        given(bomiItemAdminService.deleteItem(1L))
                .willThrow(new CIllegalArgumentException(ErrorDetail.INVALID_INPUT_VALUE));

        // when & then
        mockMvc.perform(delete("/admin/api/v1/bomi/items/1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void 순서_변경은_슬롯과_아이템_id_순서를_받아_204() throws Exception {
        // when & then
        mockMvc.perform(put("/admin/api/v1/bomi/items/order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("slot", "TOP", "itemIds", List.of(5, 3, 9)))))
                .andExpect(status().isNoContent());
        verify(bomiItemAdminService).reorderItems(argThat(request -> request.slot() == BomiSlot.TOP
                && request.itemIds().equals(List.of(5L, 3L, 9L))));
    }

    @Test
    void 순서_변경_요청의_아이템_목록이_비거나_슬롯이_없으면_400() throws Exception {
        // when & then
        mockMvc.perform(put("/admin/api/v1/bomi/items/order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("slot", "TOP", "itemIds", List.of()))))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/admin/api/v1/bomi/items/order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("itemIds", List.of(1)))))
                .andExpect(status().isBadRequest());
        verify(bomiItemAdminService, never()).reorderItems(any());
    }

    @Test
    void 순서_변경_목록이_슬롯과_다르면_400() throws Exception {
        // given
        willThrow(new CIllegalArgumentException(ErrorDetail.INVALID_INPUT_VALUE))
                .given(bomiItemAdminService)
                .reorderItems(any(BomiItemOrderRequest.class));

        // when & then
        mockMvc.perform(put("/admin/api/v1/bomi/items/order")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("slot", "TOP", "itemIds", List.of(5)))))
                .andExpect(status().isBadRequest());
    }

    private void assertCreateBadRequest(Map<String, Object> request) throws Exception {
        mockMvc.perform(post("/admin/api/v1/bomi/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
        verify(bomiItemAdminService, never()).createItem(any());
    }

    private MockMultipartFile imagePart(String filename) {
        return new MockMultipartFile("images", filename, "image/avif", new byte[] {1, 2, 3});
    }
}
