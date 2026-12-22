package me.bombom.api.v1.inquiry.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import me.bombom.api.v1.inquiry.dto.response.InquiryMemberHistoryResponse;
import org.springframework.web.bind.annotation.PathVariable;

@Tag(name = "InquiryMemberHistory", description = "문의 회원 이력 API")
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "인증 실패 (로그인 필요)", content = @Content),
        @ApiResponse(responseCode = "403", description = "권한 없음", content = @Content)
})
public interface InquiryMemberHistoryControllerApi {

    @Operation(
            summary = "문의 회원 이력 조회",
            description = "채팅방을 연 회원의 가입 정보, 구독 중인 뉴스레터(전체), 최근 받은 아티클(10개), "
                    + "이전 문의(현재 방 제외 5개)를 조회합니다. 비회원 방이거나 회원 정보가 없으면 member는 null, "
                    + "나머지는 빈 배열입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "404", description = "채팅방이 없음", content = @Content)
    })
    InquiryMemberHistoryResponse getMemberHistory(
            @Parameter(description = "채팅방 ID") @PathVariable @Positive Long roomId);
}
