package me.bombom.api.v1.notice.controller;

import jakarta.validation.Valid;

import me.bombom.api.v1.notice.dto.CreateNoticeRequest;
import me.bombom.api.v1.notice.dto.CreateNoticeResponse;
import me.bombom.api.v1.notice.dto.GetNoticeDetailResponse;
import me.bombom.api.v1.notice.dto.GetNoticeResponse;
import me.bombom.api.v1.notice.dto.GetNoticesRequest;
import me.bombom.api.v1.notice.dto.UpdateNoticeRequest;
import me.bombom.api.v1.notice.dto.UploadNoticeImageResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Notice", description = "공지사항 관리 API")
@ApiResponses({
                @ApiResponse(responseCode = "401", description = "인증 실패 (로그인 필요)", content = @Content),
                @ApiResponse(responseCode = "403", description = "권한 없음", content = @Content)
})
public interface NoticeControllerApi {

        @Operation(summary = "공지사항 목록 조회", description = "공지사항 목록을 조회합니다. (검색어, 카테고리 필터링 지원)")
        @ApiResponses({
                        @ApiResponse(responseCode = "200", description = "목록 조회 성공")
        })
        Page<GetNoticeResponse> getNotices(
                        @ParameterObject @ModelAttribute GetNoticesRequest request,
                        @ParameterObject @PageableDefault(sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable);

        @Operation(summary = "공지사항 상세 조회", description = "공지사항 상세 정보를 조회합니다.")
        @ApiResponses({
                        @ApiResponse(responseCode = "200", description = "상세 조회 성공"),
                        @ApiResponse(responseCode = "404", description = "존재하지 않는 공지사항", content = @Content)
        })
        @GetMapping("/{id}")
        GetNoticeDetailResponse getNotice(
                        @Parameter(description = "조회할 공지사항 ID") @PathVariable @Positive(message = "id는 1 이상의 값이어야 합니다.") Long id);

        @Operation(summary = "공지사항 초안 생성", description = "빈 공지사항 초안(비공개)을 생성하고 공지 id를 반환합니다. 실제 내용 등록은 수정 API가 담당합니다.")
        @ApiResponses({
                        @ApiResponse(responseCode = "201", description = "공지사항 초안 생성 성공")
        })
        CreateNoticeResponse createNotice(@Valid @RequestBody(required = false) CreateNoticeRequest request);

        @Operation(summary = "공지사항 수정", description = "공지사항 초안의 내용을 채우고 공개 여부/대표 지정을 변경합니다. 대표 공지는 전체에서 1건만 유지됩니다.")
        @ApiResponses({
                        @ApiResponse(responseCode = "200", description = "공지사항 수정 성공"),
                        @ApiResponse(responseCode = "404", description = "존재하지 않는 공지사항", content = @Content)
        })
        void updateNotice(
                        @Parameter(description = "수정할 공지사항 ID") @PathVariable @Positive(message = "id는 1 이상의 값이어야 합니다.") Long id,
                        @Valid @RequestBody UpdateNoticeRequest request);

        @Operation(summary = "공지사항 이미지 업로드", description = "공지사항 본문에 사용할 이미지를 업로드하고 이미지 id와 URL을 반환합니다. 반환된 이미지 id는 공지사항 수정 API의 referencedImageIds로 전달해야 참조 상태로 확정됩니다.")
        @ApiResponses({
                        @ApiResponse(responseCode = "201", description = "이미지 업로드 성공"),
                        @ApiResponse(responseCode = "400", description = "잘못된 요청 (파일 없음 등)", content = @Content),
                        @ApiResponse(responseCode = "404", description = "존재하지 않는 공지사항", content = @Content)
        })
        UploadNoticeImageResponse uploadNoticeImage(
                        @Parameter(description = "이미지를 업로드할 공지사항 ID") @PathVariable @Positive(message = "id는 1 이상의 값이어야 합니다.") Long noticeId,
                        @Parameter(description = "업로드할 이미지 파일") @RequestPart(value = "imageFile", required = false) MultipartFile imageFile);

        @Operation(summary = "공지사항 삭제", description = "기존 공지사항을 삭제합니다.")
        @ApiResponses({
                        @ApiResponse(responseCode = "204", description = "공지사항 삭제 성공"),
                        @ApiResponse(responseCode = "400", description = "잘못된 요청 값", content = @Content)
        })
        void deleteNotice(
                        @Parameter(description = "삭제할 공지사항 ID") @PathVariable @Positive(message = "id는 1 이상의 값이어야 합니다.") Long id);
}
