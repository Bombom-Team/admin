package me.bombom.api.v1.inquiry.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.file.dto.StoredFile;
import me.bombom.api.v1.file.service.S3FileService;
import me.bombom.api.v1.inquiry.dto.response.InquiryImageUploadResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Service
@RequiredArgsConstructor
public class InquiryImageService {

    private static final int MAX_IMAGE_COUNT = 4;
    private static final String IMAGE_PREFIX = "inquiry";
    private static final String OBJECT_KEY_START = "/" + IMAGE_PREFIX + "/";
    private static final String STATUS_TAG_NAME = "status";
    // S3 Lifecycle 규칙이 이 태그 값으로 만료 대상을 고른다. 값을 바꾸면 Lifecycle 규칙도 함께 바꿔야 한다(대소문자 구분)
    private static final String DELETED_STATUS = "DELETED";

    private final S3FileService s3FileService;

    @Value("${spring.cloud.aws.s3.inquiry-bucket}")
    private String inquiryBucketName;

    public InquiryImageUploadResponse uploadImages(List<MultipartFile> images) {
        log.info("[Inquiry] 이미지 업로드 요청: {}장", images.size());

        if (images.size() > MAX_IMAGE_COUNT) {
            throw new CIllegalArgumentException(ErrorDetail.INVALID_INPUT_VALUE)
                    .addContext(ErrorContextKeys.REASON, "이미지는 최대 4장까지 업로드할 수 있습니다.");
        }

        List<String> imageUrls = images.stream()
                .map(this::uploadImage)
                .toList();

        log.info("[Inquiry] 이미지 업로드 완료: {}장", imageUrls.size());
        return InquiryImageUploadResponse.from(imageUrls);
    }

    // 이미지 하나의 태그 처리가 실패해도 나머지 이미지는 계속 처리한다
    public void markImagesDeleted(List<String> imageUrls) {
        for (String imageUrl : imageUrls) {
            try {
                markImageDeleted(imageUrl);
            } catch (RuntimeException e) {
                log.warn("[Inquiry] 이미지 삭제 태그 처리 실패: imageUrl={}", imageUrl, e);
            }
        }
    }

    private void markImageDeleted(String imageUrl) {
        int keyStart = imageUrl.indexOf(OBJECT_KEY_START);
        if (keyStart < 0) {
            log.warn("[Inquiry] 이미지 URL에서 S3 경로(/inquiry/)를 찾지 못해 삭제 태그를 붙이지 않음: imageUrl={}", imageUrl);
            return;
        }
        String objectKey = imageUrl.substring(keyStart + 1);
        Map<String, String> tags = new HashMap<>(s3FileService.getTags(inquiryBucketName, objectKey));
        tags.put(STATUS_TAG_NAME, DELETED_STATUS);
        s3FileService.putTags(inquiryBucketName, objectKey, tags);
    }

    private String uploadImage(MultipartFile image) {
        try {
            StoredFile storedFile = s3FileService.uploadToBucketWithS3Url(image, inquiryBucketName, IMAGE_PREFIX);
            return storedFile.fileUrl();
        } catch (RuntimeException e) {
            log.warn("[Inquiry] 이미지 업로드 실패: filename={}", image.getOriginalFilename(), e);
            throw e;
        }
    }
}
