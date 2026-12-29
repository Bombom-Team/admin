package me.bombom.api.v1.bomi.service;

import io.awspring.cloud.s3.ObjectMetadata;
import io.awspring.cloud.s3.S3Template;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.CServerErrorException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.file.dto.StoredFile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectTaggingRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.Tag;

/**
 * 봄이 레이어 이미지(AVIF)를 S3에 받은 그대로 올린다. S3FileService는 이미지를 1000×1000으로 줄이고 다시 압축해 900×1230 레이어의 위치가 어긋나므로 쓰지 않는다.
 * <p>
 * 올린 이미지는 PENDING 태그로 시작하고, 아이템 저장에 쓰일 때 ACTIVE로 바뀐다. 아이템에 쓰이지 않은 PENDING 이미지는 S3 Lifecycle 규칙이 지운다.
 */
@Slf4j
@Component
public class BomiImageStorage {

    private static final String KEY_PREFIX = "items/";
    private static final String EXTENSION = ".avif";
    private static final String CONTENT_TYPE = "image/avif";
    private static final String CACHE_CONTROL = "public, max-age=31536000, immutable";

    // 태그 이름이나 값을 바꾸면 bombom-bomi 버킷의 Lifecycle 규칙도 함께 바꿔야 한다(대소문자 구분).
    private static final String STATUS_TAG_NAME = "status";
    private static final String PENDING_STATUS = "PENDING";
    private static final String ACTIVE_STATUS = "ACTIVE";
    private static final String DELETED_STATUS = "DELETED";
    // 어드민에서 올린 이미지 키. 시드 이미지(items/hair-basic-... 등)는 이 형식이 아니다
    private static final Pattern UPLOADED_KEY = Pattern.compile(
            KEY_PREFIX + "[a-z]+-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\" + EXTENSION
    );
    private static final Duration TAGGING_API_CALL_TIMEOUT = Duration.ofSeconds(3);

    private final S3Template s3Template;
    private final S3Client s3Client;
    private final String bucketName;
    private final String publicUrlPrefix;

    public BomiImageStorage(
            S3Template s3Template,
            S3Client s3Client,
            @Value("${spring.cloud.aws.s3.bomi-bucket}") String bucketName,
            @Value("${spring.cloud.aws.region.static}") String region
    ) {
        this.s3Template = s3Template;
        this.s3Client = s3Client;
        this.bucketName = bucketName;
        this.publicUrlPrefix = "https://" + bucketName + ".s3." + region + ".amazonaws.com/";
    }

    /**
     * items/{슬롯 소문자}-{UUID}.avif 키에 status=PENDING 태그를 붙여 올리고(PutObject 한 번) S3 공개 URL을 돌려준다.
     */
    public StoredFile upload(BomiSlot slot, byte[] content) {
        String objectKey = KEY_PREFIX + slot.name().toLowerCase(Locale.ROOT) + "-" + UUID.randomUUID() + EXTENSION;
        ObjectMetadata metadata = ObjectMetadata.builder()
                .contentType(CONTENT_TYPE)
                .cacheControl(CACHE_CONTROL)
                .tagging(STATUS_TAG_NAME + "=" + PENDING_STATUS)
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
        String fileUrl = publicUrlPrefix + objectKey;
        log.info("[Bomi] S3 이미지 업로드 완료: {}", fileUrl);
        return new StoredFile(objectKey, fileUrl);
    }

    /**
     * 아이템에 쓰인 이미지의 태그를 status=ACTIVE로 바꿔 Lifecycle 만료 대상에서 뺀다. PutObjectTagging은 태그 전체를 덮어쓰는데, 봄이 이미지에는 status 태그 하나만
     * 둔다.
     */
    public void activate(String objectKey) {
        try {
            putStatusTag(objectKey, ACTIVE_STATUS);
        } catch (SdkException e) {
            if (isMissingObject(e)) {
                throw new CIllegalArgumentException(ErrorDetail.INVALID_INPUT_VALUE)
                        .addContext(ErrorContextKeys.REASON, "이미지가 만료되었습니다. 다시 올려 주세요")
                        .addContext("objectKey", objectKey);
            }
            log.warn("[Bomi] S3 이미지 태그 변경 실패: bucket={}, key={}", bucketName, objectKey, e);
            throw new CServerErrorException(ErrorDetail.EXTERNAL_API_ERROR)
                    .addContext(ErrorContextKeys.OPERATION, "activateBomiImage")
                    .addContext("bucketName", bucketName)
                    .addContext("objectKey", objectKey);
        }
    }

    /**
     * 삭제한 아이템의 이미지에 status=DELETED 태그를 붙여 Lifecycle 규칙이 지우게 한다. 시드 이미지는 DEV·PROD DB가 함께 쓰므로 어드민에서 올린 이미지에만 붙인다.
     */
    public void markDeleted(String imageUrl) {
        if (imageUrl == null || !imageUrl.startsWith(publicUrlPrefix)) {
            return;
        }
        String objectKey = imageUrl.substring(publicUrlPrefix.length());
        if (!UPLOADED_KEY.matcher(objectKey).matches()) {
            return;
        }
        try {
            putStatusTag(objectKey, DELETED_STATUS);
        } catch (SdkException e) {
            if (isMissingObject(e)) {
                return;
            }
            throw e;
        }
    }

    private void putStatusTag(String objectKey, String status) {
        PutObjectTaggingRequest request = PutObjectTaggingRequest.builder()
                .bucket(bucketName)
                .key(objectKey)
                .tagging(tagging -> tagging.tagSet(Tag.builder()
                        .key(STATUS_TAG_NAME)
                        .value(status)
                        .build()))
                .overrideConfiguration(configuration -> configuration.apiCallTimeout(TAGGING_API_CALL_TIMEOUT))
                .build();
        s3Client.putObjectTagging(request);
    }

    public String toObjectKey(String imageUrl) {
        String itemsUrlPrefix = publicUrlPrefix + KEY_PREFIX;
        if (imageUrl == null || !imageUrl.startsWith(itemsUrlPrefix)) {
            throw notOurImage(imageUrl);
        }
        String fileName = imageUrl.substring(itemsUrlPrefix.length());
        if (fileName.isEmpty() || fileName.contains("/") || fileName.contains("?") || fileName.contains("#")) {
            throw notOurImage(imageUrl);
        }
        return KEY_PREFIX + fileName;
    }

    // 업로드 후 아이템에 쓰이지 않은 채 하루가 지나면 Lifecycle 규칙이 지워 객체가 없다
    private boolean isMissingObject(SdkException e) {
        return e instanceof NoSuchKeyException
                || (e instanceof S3Exception s3Exception && s3Exception.statusCode() == HttpStatus.NOT_FOUND.value());
    }

    private CIllegalArgumentException notOurImage(String imageUrl) {
        return new CIllegalArgumentException(ErrorDetail.INVALID_INPUT_VALUE)
                .addContext(ErrorContextKeys.OPERATION, "toBomiImageObjectKey")
                .addContext(ErrorContextKeys.REASON, "봄이 이미지 버킷의 items/ 경로 URL이 아닙니다")
                .addContext("imageUrl", String.valueOf(imageUrl));
    }
}
