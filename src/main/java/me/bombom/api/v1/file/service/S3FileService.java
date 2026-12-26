package me.bombom.api.v1.file.service;

import io.awspring.cloud.s3.S3Template;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import me.bombom.api.v1.common.exception.CServerErrorException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.file.dto.StoredFile;
import net.coobird.thumbnailator.Thumbnails;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.awscore.AwsRequestOverrideConfiguration;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.Tag;

@Slf4j
@Service
@RequiredArgsConstructor
public class S3FileService {

    private static final int MAX_WIDTH = 1000;
    private static final int MAX_HEIGHT = 1000;
    private static final double OUTPUT_QUALITY = 0.8;
    private static final Duration TAGGING_API_CALL_TIMEOUT = Duration.ofSeconds(3);

    private final S3Template s3Template;
    private final S3Client s3Client;

    @Value("${spring.cloud.aws.s3.challenge-bucket}")
    private String challengeBucketName;

    @Value("${spring.cloud.aws.region.static}")
    private String region;

    @Value("${spring.cloud.aws.cloudfront.domain:}")
    private String cloudFrontDomain;

    public StoredFile uploadToBucketWithMetadata(
            MultipartFile file,
            String targetBucketName,
            String prefix
    ) {
        String storeFileName = createStoreFileName(file, prefix);
        return uploadToBucketWithMetadata(file, targetBucketName, storeFileName, cloudFrontDomain);
    }

    public StoredFile uploadToBucketWithS3Url(
            MultipartFile file,
            String targetBucketName,
            String prefix
    ) {
        String storeFileName = createStoreFileName(file, prefix);
        return uploadToBucketWithMetadata(file, targetBucketName, storeFileName, null);
    }

    private StoredFile uploadToBucketWithMetadata(
            MultipartFile file,
            String targetBucketName,
            String objectKey,
            String publicDomain
    ) {
        try (InputStream inputStream = file.getInputStream()) {
            InputStream uploadStream = inputStream;

            if (isImage(file)) {
                uploadStream = resizeImage(inputStream);
            }

            s3Template.upload(targetBucketName, objectKey, uploadStream);
            String fileUrl = getFileUrl(targetBucketName, objectKey, publicDomain);
            log.info("S3 Upload Success: {}", fileUrl);
            return new StoredFile(objectKey, fileUrl);
        } catch (IOException e) {
            log.warn("S3 Upload Failed: bucket={}, key={}", targetBucketName, objectKey, e);
            throw new CServerErrorException(ErrorDetail.EXTERNAL_API_ERROR)
                    .addContext(ErrorContextKeys.OPERATION, "s3Upload");
        }
    }

    /**
     * 외부에서 내려받은 이미지 바이트를 올린다. 리사이즈할 수 없는 형식(svg, ico 등)은 원본 그대로 올린다.
     */
    public StoredFile uploadImageBytesToBucketWithMetadata(
            byte[] content,
            String contentType,
            String targetBucketName,
            String prefix
    ) {
        String objectKey = createStoreFileName(prefix, getExtensionFromContentType(contentType));
        try (InputStream uploadStream = resizeOrOriginal(content)) {
            s3Template.upload(targetBucketName, objectKey, uploadStream);
            String fileUrl = getFileUrl(targetBucketName, objectKey, cloudFrontDomain);
            log.info("S3 Upload Success: {}", fileUrl);
            return new StoredFile(objectKey, fileUrl);
        } catch (IOException e) {
            log.warn("S3 Upload Failed: bucket={}, key={}", targetBucketName, objectKey, e);
            throw new CServerErrorException(ErrorDetail.EXTERNAL_API_ERROR)
                    .addContext(ErrorContextKeys.OPERATION, "s3Upload");
        }
    }

    public List<String> listChallengeImages() {
        return s3Template.listObjects(challengeBucketName, "").stream()
                .map(resource -> "https://" + challengeBucketName + ".s3." + region + ".amazonaws.com/" + resource.getFilename())
                .toList();
    }

    public String uploadToChallengeBucket(MultipartFile file, String fileName) {
        String ext = extractExt(file);
        String storeFileName = fileName + "." + ext;

        try (InputStream inputStream = file.getInputStream()) {
            InputStream uploadStream = inputStream;
            if (isImage(file)) {
                uploadStream = resizeImage(inputStream);
            }

            s3Template.upload(challengeBucketName, storeFileName, uploadStream);
            String fileUrl = "https://" + challengeBucketName + ".s3." + region + ".amazonaws.com/" + storeFileName;
            log.info("S3 Challenge Daily Guide 이미지 업로드 성공: {}", fileUrl);
            return fileUrl;
        } catch (IOException e) {
            throw new CServerErrorException(ErrorDetail.EXTERNAL_API_ERROR)
                    .addContext(ErrorContextKeys.OPERATION, "s3ChallengeUpload");
        }
    }

    public Map<String, String> getTags(String bucketName, String objectKey) {
        try {
            return s3Client.getObjectTagging(request -> request.bucket(bucketName)
                            .key(objectKey)
                            .overrideConfiguration(this::applyTaggingTimeout))
                    .tagSet()
                    .stream()
                    .collect(Collectors.toMap(Tag::key, Tag::value));
        } catch (SdkException e) {
            throw new CServerErrorException(ErrorDetail.EXTERNAL_API_ERROR)
                    .addContext(ErrorContextKeys.OPERATION, "s3GetObjectTagging")
                    .addContext("bucketName", bucketName)
                    .addContext("objectKey", objectKey);
        }
    }

    // PutObjectTagging은 기존 태그 전체를 덮어쓰므로, 유지할 태그까지 모두 담아서 넘겨야 한다
    public void putTags(String bucketName, String objectKey, Map<String, String> tags) {
        List<Tag> tagSet = tags.entrySet()
                .stream()
                .map(tag -> Tag.builder().key(tag.getKey()).value(tag.getValue()).build())
                .toList();
        try {
            s3Client.putObjectTagging(request -> request.bucket(bucketName)
                    .key(objectKey)
                    .tagging(tagging -> tagging.tagSet(tagSet))
                    .overrideConfiguration(this::applyTaggingTimeout));
        } catch (SdkException e) {
            throw new CServerErrorException(ErrorDetail.EXTERNAL_API_ERROR)
                    .addContext(ErrorContextKeys.OPERATION, "s3PutObjectTagging")
                    .addContext("bucketName", bucketName)
                    .addContext("objectKey", objectKey);
        }
    }

    private void applyTaggingTimeout(AwsRequestOverrideConfiguration.Builder configuration) {
        configuration.apiCallTimeout(TAGGING_API_CALL_TIMEOUT);
    }

    private String getFileUrl(String targetBucketName, String objectKey, String publicDomain) {
        if (StringUtils.hasText(publicDomain)) {
            return publicDomain + "/" + objectKey;
        }
        try {
            return s3Template.download(targetBucketName, objectKey).getURL().toString();
        } catch (IOException e) {
            log.warn("S3 GetUrl Failed: bucket={}, key={}", targetBucketName, objectKey, e);
            throw new CServerErrorException(ErrorDetail.EXTERNAL_API_ERROR)
                    .addContext(ErrorContextKeys.OPERATION, "s3GetUrl");
        }
    }

    private InputStream resizeImage(InputStream inputStream) throws IOException {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        Thumbnails.of(inputStream)
                .size(MAX_WIDTH, MAX_HEIGHT)
                .outputQuality(OUTPUT_QUALITY)
                .toOutputStream(outputStream);
        return new ByteArrayInputStream(outputStream.toByteArray());
    }

    private InputStream resizeOrOriginal(byte[] content) {
        try {
            return resizeImage(new ByteArrayInputStream(content));
        } catch (IOException e) {
            return new ByteArrayInputStream(content);
        }
    }

    private boolean isImage(MultipartFile file) {
        String contentType = file.getContentType();
        return contentType != null && contentType.startsWith("image/");
    }

    private String createStoreFileName(MultipartFile file, String prefix) {
        return createStoreFileName(prefix, extractExt(file));
    }

    private String createStoreFileName(String prefix, String ext) {
        String uuid = UUID.randomUUID().toString();
        String datePath = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMM"));
        return prefix + "/" + datePath + "/" + uuid + "." + ext;
    }

    private String extractExt(MultipartFile file) {
        String ext = StringUtils.getFilenameExtension(file.getOriginalFilename());
        if (StringUtils.hasText(ext)) {
            return ext;
        }
        return getExtensionFromContentType(file.getContentType());
    }

    private String getExtensionFromContentType(String contentType) {
        if (!StringUtils.hasText(contentType)) {
            return "jpg";
        }

        if (contentType.contains("png")) {
            return "png";
        }
        if (contentType.contains("gif")) {
            return "gif";
        }
        if (contentType.contains("webp")) {
            return "webp";
        }
        if (contentType.contains("jpeg")) {
            return "jpg";
        }
        if (contentType.contains("svg")) {
            return "svg";
        }
        if (contentType.contains("icon")) {
            return "ico";
        }

        return "jpg";
    }
}
