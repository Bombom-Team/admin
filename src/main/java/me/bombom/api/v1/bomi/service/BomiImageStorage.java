package me.bombom.api.v1.bomi.service;

import io.awspring.cloud.s3.ObjectMetadata;
import io.awspring.cloud.s3.S3Template;
import java.io.ByteArrayInputStream;
import java.util.Locale;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import me.bombom.api.v1.common.exception.CServerErrorException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.file.dto.StoredFile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 봄이 레이어 이미지(AVIF)를 S3에 받은 그대로 올린다. S3FileService는 이미지를 1000×1000으로 줄이고 다시 압축해 900×1230 레이어의 위치가 어긋나므로 쓰지 않는다.
 */
@Slf4j
@Component
public class BomiImageStorage {

    private static final String KEY_PREFIX = "items/";
    private static final String EXTENSION = ".avif";
    private static final String CONTENT_TYPE = "image/avif";
    private static final String CACHE_CONTROL = "public, max-age=31536000, immutable";

    private final S3Template s3Template;
    private final String bucketName;
    private final String region;

    public BomiImageStorage(
            S3Template s3Template,
            @Value("${spring.cloud.aws.s3.bomi-bucket:bombom-bomi}") String bucketName,
            @Value("${spring.cloud.aws.region.static}") String region
    ) {
        this.s3Template = s3Template;
        this.bucketName = bucketName;
        this.region = region;
    }

    /**
     * items/{슬롯 소문자}-{UUID}.avif 키로 올리고 S3 공개 URL을 돌려준다.
     */
    public StoredFile upload(BomiSlot slot, byte[] content) {
        String objectKey = KEY_PREFIX + slot.name().toLowerCase(Locale.ROOT) + "-" + UUID.randomUUID() + EXTENSION;
        ObjectMetadata metadata = ObjectMetadata.builder()
                .contentType(CONTENT_TYPE)
                .cacheControl(CACHE_CONTROL)
                .build();
        try {
            s3Template.upload(bucketName, objectKey, new ByteArrayInputStream(content), metadata);
        } catch (RuntimeException e) {
            log.warn("[Bomi] S3 이미지 업로드 실패: bucket={}, key={}", bucketName, objectKey, e);
            throw new CServerErrorException(ErrorDetail.EXTERNAL_API_ERROR)
                    .addContext(ErrorContextKeys.OPERATION, "uploadBomiImage")
                    .addContext("bucketName", bucketName)
                    .addContext("objectKey", objectKey);
        }
        String fileUrl = "https://" + bucketName + ".s3." + region + ".amazonaws.com/" + objectKey;
        log.info("[Bomi] S3 이미지 업로드 완료: {}", fileUrl);
        return new StoredFile(objectKey, fileUrl);
    }

    /**
     * 올린 이미지를 지운다. 아이템 저장이 실패했을 때 이번 요청에서 올린 이미지를 정리하는 데 쓴다.
     */
    public void delete(String objectKey) {
        try {
            s3Template.deleteObject(bucketName, objectKey);
        } catch (RuntimeException e) {
            log.warn("[Bomi] S3 이미지 삭제 실패: bucket={}, key={}", bucketName, objectKey, e);
            throw new CServerErrorException(ErrorDetail.EXTERNAL_API_ERROR)
                    .addContext(ErrorContextKeys.OPERATION, "deleteBomiImage")
                    .addContext("bucketName", bucketName)
                    .addContext("objectKey", objectKey);
        }
        log.info("[Bomi] S3 이미지 삭제 완료: bucket={}, key={}", bucketName, objectKey);
    }
}
