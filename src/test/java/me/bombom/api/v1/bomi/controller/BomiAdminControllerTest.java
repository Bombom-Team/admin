package me.bombom.api.v1.bomi.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;
import me.bombom.api.v1.bomi.domain.BomiMemberSort;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import me.bombom.api.v1.bomi.dto.request.BomiMembersRequest;
import me.bombom.api.v1.bomi.dto.request.GrantBomiItemRequest;
import me.bombom.api.v1.bomi.dto.response.BomiItemResponse;
import me.bombom.api.v1.bomi.dto.response.GrantBomiItemResponse;
import me.bombom.api.v1.bomi.service.BomiAdminService;
import me.bombom.api.v1.common.support.ControllerTestSupport;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest(controllers = BomiAdminController.class)
class BomiAdminControllerTest extends ControllerTestSupport {

    @MockitoBean
    private BomiAdminService bomiAdminService;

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
                3L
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
}
