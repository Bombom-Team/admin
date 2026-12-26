package me.bombom.api.v1.inquiry.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import me.bombom.api.v1.common.support.ControllerTestSupport;
import me.bombom.api.v1.common.support.LoginAdminTestConfig;
import me.bombom.api.v1.inquiry.domain.InquirerType;
import me.bombom.api.v1.inquiry.domain.InquiryStatus;
import me.bombom.api.v1.inquiry.dto.request.AssignInquiryRoomRequest;
import me.bombom.api.v1.inquiry.dto.request.GetInquiryRoomsRequest;
import me.bombom.api.v1.inquiry.dto.request.UpdateInquiryRoomCategoryRequest;
import me.bombom.api.v1.inquiry.dto.request.UpdateInquiryRoomStatusRequest;
import me.bombom.api.v1.inquiry.dto.response.InquiryRoomResponse;
import me.bombom.api.v1.inquiry.dto.response.LastMessageResponse;
import me.bombom.api.v1.inquiry.domain.InquirySenderType;
import me.bombom.api.v1.inquiry.service.InquiryRoomService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest(controllers = InquiryRoomController.class)
@Import(LoginAdminTestConfig.class)
class InquiryRoomControllerTest extends ControllerTestSupport {

    @MockitoBean
    private InquiryRoomService inquiryRoomService;

    @Test
    @DisplayName("채팅방 목록을 조회한다.")
    void 채팅방_목록_조회() throws Exception {
        // given
        LastMessageResponse lastMessage = new LastMessageResponse(
                "안녕하세요", InquirySenderType.ADMIN, "상추", LocalDateTime.now());
        InquiryRoomResponse response = new InquiryRoomResponse(
                1L, 10L, InquiryStatus.UNCONFIRMED, 100L, "상추",
                InquirerType.MEMBER, null, "메이", "may@example.com", lastMessage,
                LocalDateTime.now(), null);
        given(inquiryRoomService.getRooms(any(GetInquiryRoomsRequest.class), any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(response), PageRequest.of(0, 20), 1));

        // when & then
        mockMvc.perform(get("/admin/api/v1/inquiries/rooms"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1L))
                .andExpect(jsonPath("$.content[0].assigneeNickname").value("상추"))
                .andExpect(jsonPath("$.content[0].inquirerType").value("MEMBER"))
                .andExpect(jsonPath("$.content[0].inquirerNickname").value("메이"))
                .andExpect(jsonPath("$.content[0].inquirerEmail").value("may@example.com"))
                .andExpect(jsonPath("$.content[0].lastMessage.content").value("안녕하세요"))
                .andExpect(jsonPath("$.content[0].lastMessage.adminNickname").value("상추"));
    }

    @Test
    @DisplayName("담당자를 지정한다.")
    void 담당자_지정() throws Exception {
        // given
        AssignInquiryRoomRequest request = new AssignInquiryRoomRequest(100L, null);

        // when & then
        mockMvc.perform(patch("/admin/api/v1/inquiries/rooms/1/assignee")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        verify(inquiryRoomService).assignRoom(any(Long.class), any(AssignInquiryRoomRequest.class));
    }

    @Test
    void 담당자_지정_요청의_현재_담당자가_서비스로_전달된다() throws Exception {
        // given
        String body = """
                {"assigneeId": 100, "currentAssigneeId": 200}
                """;
        ArgumentCaptor<AssignInquiryRoomRequest> captor = ArgumentCaptor.forClass(AssignInquiryRoomRequest.class);

        // when
        mockMvc.perform(patch("/admin/api/v1/inquiries/rooms/1/assignee")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());

        // then
        verify(inquiryRoomService).assignRoom(eq(1L), captor.capture());
        assertThat(captor.getValue().assigneeId()).isEqualTo(100L);
        assertThat(captor.getValue().currentAssigneeId()).isEqualTo(200L);
    }

    @Test
    @DisplayName("채팅방 상태를 변경한다.")
    void 상태_변경() throws Exception {
        // given
        UpdateInquiryRoomStatusRequest request = new UpdateInquiryRoomStatusRequest(InquiryStatus.DONE);

        // when & then
        mockMvc.perform(patch("/admin/api/v1/inquiries/rooms/1/status")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        verify(inquiryRoomService).changeStatus(any(Long.class), any(UpdateInquiryRoomStatusRequest.class));
    }

    @Test
    @DisplayName("문의 카테고리를 변경한다.")
    void 카테고리_변경() throws Exception {
        // given
        UpdateInquiryRoomCategoryRequest request = new UpdateInquiryRoomCategoryRequest(20L);

        // when & then
        mockMvc.perform(patch("/admin/api/v1/inquiries/rooms/1/category")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk());

        verify(inquiryRoomService).changeCategory(any(Long.class), any(UpdateInquiryRoomCategoryRequest.class));
    }

    @Test
    void 쉼표로_구분한_상태_목록이_바인딩된다() throws Exception {
        // given
        given(inquiryRoomService.getRooms(any(GetInquiryRoomsRequest.class), any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));
        ArgumentCaptor<GetInquiryRoomsRequest> captor = ArgumentCaptor.forClass(GetInquiryRoomsRequest.class);

        // when
        mockMvc.perform(get("/admin/api/v1/inquiries/rooms")
                        .param("statuses", "UNCONFIRMED,IN_PROGRESS"))
                .andExpect(status().isOk());

        // then
        verify(inquiryRoomService).getRooms(captor.capture(), any(Pageable.class));
        assertThat(captor.getValue().statuses())
                .containsExactly(InquiryStatus.UNCONFIRMED, InquiryStatus.IN_PROGRESS);
    }

    @Test
    void 반복된_상태_파라미터가_목록으로_바인딩된다() throws Exception {
        // given
        given(inquiryRoomService.getRooms(any(GetInquiryRoomsRequest.class), any(Pageable.class)))
                .willReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));
        ArgumentCaptor<GetInquiryRoomsRequest> captor = ArgumentCaptor.forClass(GetInquiryRoomsRequest.class);

        // when
        mockMvc.perform(get("/admin/api/v1/inquiries/rooms")
                        .param("statuses", "DONE")
                        .param("statuses", "ON_HOLD"))
                .andExpect(status().isOk());

        // then
        verify(inquiryRoomService).getRooms(captor.capture(), any(Pageable.class));
        assertThat(captor.getValue().statuses())
                .containsExactly(InquiryStatus.DONE, InquiryStatus.ON_HOLD);
    }

    @Test
    void 담당자를_해제한다() throws Exception {
        // when & then
        mockMvc.perform(delete("/admin/api/v1/inquiries/rooms/1/assignee")
                        .param("currentAssigneeId", "100")
                        .with(csrf()))
                .andExpect(status().isOk());

        verify(inquiryRoomService).unassignRoom(eq(1L), eq(100L));
    }

    @Test
    void 현재_담당자_없이_담당자_해제를_요청하면_400을_반환한다() throws Exception {
        // when & then
        mockMvc.perform(delete("/admin/api/v1/inquiries/rooms/1/assignee")
                        .with(csrf()))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(inquiryRoomService);
    }

    @Test
    void 채팅방을_삭제하면_204를_반환한다() throws Exception {
        // when & then
        mockMvc.perform(delete("/admin/api/v1/inquiries/rooms/1"))
                .andExpect(status().isNoContent());
        verify(inquiryRoomService).deleteRoom(
                argThat(admin -> admin.getId().equals(LoginAdminTestConfig.LOGIN_ADMIN_ID)),
                eq(1L));
    }
}
