package me.bombom.api.v1.inquiry.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.Map;
import me.bombom.api.v1.common.exception.CServerErrorException;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.file.dto.StoredFile;
import me.bombom.api.v1.file.service.S3FileService;
import me.bombom.api.v1.inquiry.dto.response.InquiryImageUploadResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

@ExtendWith(MockitoExtension.class)
class InquiryImageServiceTest {

    @Mock
    private S3FileService s3FileService;

    @InjectMocks
    private InquiryImageService inquiryImageService;

    @Test
    @DisplayName("이미지를 업로드하면 URL 목록을 반환한다.")
    void 이미지_업로드_성공() {
        // given
        ReflectionTestUtils.setField(inquiryImageService, "inquiryBucketName", "bombom-inquiry");
        MultipartFile image = new MockMultipartFile("images", "test.png", "image/png", new byte[] {1, 2, 3});
        given(s3FileService.uploadToBucketWithS3Url(any(MultipartFile.class), anyString(), anyString()))
                .willReturn(new StoredFile("inquiry/202609/test.png", "https://bombom-inquiry.s3.ap-northeast-2.amazonaws.com/inquiry/202609/test.png"));

        // when
        InquiryImageUploadResponse response = inquiryImageService.uploadImages(List.of(image));

        // then
        assertThat(response.imageUrls())
                .containsExactly("https://bombom-inquiry.s3.ap-northeast-2.amazonaws.com/inquiry/202609/test.png");
    }

    @Test
    @DisplayName("이미지가 4장을 초과하면 예외가 발생한다.")
    void 이미지_4장_초과_업로드_실패() {
        // given
        ReflectionTestUtils.setField(inquiryImageService, "inquiryBucketName", "bombom-inquiry");
        List<MultipartFile> images = List.of(
                new MockMultipartFile("images", "1.png", "image/png", new byte[] {1}),
                new MockMultipartFile("images", "2.png", "image/png", new byte[] {1}),
                new MockMultipartFile("images", "3.png", "image/png", new byte[] {1}),
                new MockMultipartFile("images", "4.png", "image/png", new byte[] {1}),
                new MockMultipartFile("images", "5.png", "image/png", new byte[] {1}));

        // when & then
        assertThatThrownBy(() -> inquiryImageService.uploadImages(images))
                .isInstanceOf(CIllegalArgumentException.class);
    }

    @Test
    void 삭제_태그를_붙일_때_기존_태그는_유지하고_status만_바꾼다() {
        // given
        ReflectionTestUtils.setField(inquiryImageService, "inquiryBucketName", "bombom-inquiry");
        String imageUrl = "https://bombom-inquiry.s3.ap-northeast-2.amazonaws.com/inquiry/202612/a.png";
        given(s3FileService.getTags("bombom-inquiry", "inquiry/202612/a.png"))
                .willReturn(Map.of("status", "linked", "member-id", "10"));

        // when
        inquiryImageService.markImagesDeleted(List.of(imageUrl));

        // then
        verify(s3FileService).putTags(
                "bombom-inquiry",
                "inquiry/202612/a.png",
                Map.of("status", "DELETED", "member-id", "10"));
    }

    @Test
    void CloudFront_도메인으로_저장된_이미지도_object_key를_추출한다() {
        // given
        ReflectionTestUtils.setField(inquiryImageService, "inquiryBucketName", "bombom-inquiry");
        String imageUrl = "https://dovaa49jxd8mm.cloudfront.net/inquiry/202609/b.png";
        given(s3FileService.getTags("bombom-inquiry", "inquiry/202609/b.png")).willReturn(Map.of());

        // when
        inquiryImageService.markImagesDeleted(List.of(imageUrl));

        // then
        verify(s3FileService).putTags("bombom-inquiry", "inquiry/202609/b.png", Map.of("status", "DELETED"));
    }

    @Test
    void 문의_이미지_경로가_아니면_태그를_붙이지_않는다() {
        // given
        ReflectionTestUtils.setField(inquiryImageService, "inquiryBucketName", "bombom-inquiry");

        // when
        inquiryImageService.markImagesDeleted(List.of("https://example.com/other/c.png"));

        // then
        verify(s3FileService, never()).putTags(anyString(), anyString(), any());
    }

    @Test
    void 한_이미지의_태그_처리가_실패해도_나머지_이미지는_계속_처리한다() {
        // given
        ReflectionTestUtils.setField(inquiryImageService, "inquiryBucketName", "bombom-inquiry");
        String failedUrl = "https://bombom-inquiry.s3.ap-northeast-2.amazonaws.com/inquiry/202612/fail.png";
        String okUrl = "https://bombom-inquiry.s3.ap-northeast-2.amazonaws.com/inquiry/202612/ok.png";
        willThrow(new CServerErrorException(ErrorDetail.EXTERNAL_API_ERROR))
                .given(s3FileService).getTags("bombom-inquiry", "inquiry/202612/fail.png");
        given(s3FileService.getTags("bombom-inquiry", "inquiry/202612/ok.png")).willReturn(Map.of());

        // when
        inquiryImageService.markImagesDeleted(List.of(failedUrl, okUrl));

        // then
        verify(s3FileService).putTags(eq("bombom-inquiry"), eq("inquiry/202612/ok.png"), any());
        verify(s3FileService, never()).putTags(eq("bombom-inquiry"), eq("inquiry/202612/fail.png"), any());
    }
}
