package me.bombom.api.v1.inquiry.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import me.bombom.api.v1.inquiry.dto.request.UpdateInquirySettingRequest;
import me.bombom.api.v1.inquiry.dto.response.InquirySettingResponse;
import org.springframework.web.bind.annotation.RequestBody;

@Tag(name = "InquirySetting", description = "문의 설정 API")
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "인증 실패 (로그인 필요)", content = @Content),
        @ApiResponse(responseCode = "403", description = "권한 없음", content = @Content),
        @ApiResponse(responseCode = "404", description = "설정 행이 없음", content = @Content)
})
public interface InquirySettingControllerApi {

    @Operation(summary = "문의 설정 조회", description = "고객에게 노출할 문의 기간(개월)을 조회합니다.")
    @ApiResponses({ @ApiResponse(responseCode = "200", description = "조회 성공") })
    InquirySettingResponse getSetting();

    @Operation(summary = "문의 설정 변경", description = "고객에게 노출할 문의 기간(개월)을 변경합니다. 모든 어드민이 변경할 수 있습니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "변경 성공"),
            @ApiResponse(responseCode = "400", description = "visibleMonths 누락 또는 1 미만", content = @Content)
    })
    void updateSetting(@Valid @RequestBody UpdateInquirySettingRequest request);
}
