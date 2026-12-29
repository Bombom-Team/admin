package me.bombom.api.v1.bomi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.awspring.cloud.s3.ObjectMetadata;
import io.awspring.cloud.s3.S3Exception;
import io.awspring.cloud.s3.S3Template;
import java.io.IOException;
import java.io.InputStream;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.CServerErrorException;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.file.dto.StoredFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectTaggingRequest;

class BomiImageStorageTest {

    private static final String BUCKET = "bombom-bomi";
    private static final String REGION = "ap-northeast-2";
    private static final String ITEMS_URL = "https://bombom-bomi.s3.ap-northeast-2.amazonaws.com/items/";

    private final S3Template s3Template = mock(S3Template.class);
    private final S3Client s3Client = mock(S3Client.class);
    private final BomiImageStorage storage = new BomiImageStorage(s3Template, s3Client, BUCKET, REGION);

    @Test
    void 슬롯_소문자와_UUID로_키를_만들어_PENDING_태그와_AVIF_메타데이터를_붙여_그대로_올리고_S3_공개_URL을_준다()
            throws IOException {
        // given
        byte[] content = {1, 2, 3, 4};
        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<InputStream> streamCaptor = ArgumentCaptor.forClass(InputStream.class);
        ArgumentCaptor<ObjectMetadata> metadataCaptor = ArgumentCaptor.forClass(ObjectMetadata.class);

        // when
        StoredFile storedFile = storage.upload(BomiSlot.HEAD, content);

        // then
        verify(s3Template).upload(eq(BUCKET), keyCaptor.capture(), streamCaptor.capture(), metadataCaptor.capture());
        String objectKey = keyCaptor.getValue();
        byte[] uploaded = streamCaptor.getValue().readAllBytes();
        ObjectMetadata metadata = metadataCaptor.getValue();
        assertSoftly(softly -> {
            softly.assertThat(objectKey).matches("items/head-[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.avif");
            softly.assertThat(uploaded).containsExactly(content);
            softly.assertThat(metadata.getContentType()).isEqualTo("image/avif");
            softly.assertThat(metadata.getCacheControl()).isEqualTo("public, max-age=31536000, immutable");
            softly.assertThat(metadata.getTagging()).isEqualTo("status=PENDING");
            softly.assertThat(storedFile.objectKey()).isEqualTo(objectKey);
            softly.assertThat(storedFile.fileUrl())
                    .isEqualTo("https://bombom-bomi.s3.ap-northeast-2.amazonaws.com/" + objectKey);
        });
    }

    @Test
    void 같은_슬롯에_올려도_키가_겹치지_않는다() {
        // when
        StoredFile first = storage.upload(BomiSlot.TOP, new byte[] {1});
        StoredFile second = storage.upload(BomiSlot.TOP, new byte[] {1});

        // then
        assertThat(first.objectKey()).isNotEqualTo(second.objectKey());
    }

    @Test
    void 업로드가_실패하면_외부_연동_예외를_던진다() {
        // given
        given(s3Template.upload(anyString(), anyString(), any(InputStream.class), any(ObjectMetadata.class)))
                .willThrow(new S3Exception("업로드 실패", new RuntimeException()));

        // when & then
        assertThatThrownBy(() -> storage.upload(BomiSlot.TOP, new byte[] {1}))
                .isInstanceOf(CServerErrorException.class);
    }

    @Test
    void 활성화하면_태그를_status_ACTIVE_하나로_바꾼다() {
        // given
        ArgumentCaptor<PutObjectTaggingRequest> captor = ArgumentCaptor.forClass(PutObjectTaggingRequest.class);

        // when
        storage.activate("items/top-abc.avif");

        // then
        verify(s3Client).putObjectTagging(captor.capture());
        PutObjectTaggingRequest request = captor.getValue();
        assertSoftly(softly -> {
            softly.assertThat(request.bucket()).isEqualTo(BUCKET);
            softly.assertThat(request.key()).isEqualTo("items/top-abc.avif");
            softly.assertThat(request.tagging().tagSet())
                    .singleElement()
                    .satisfies(tag -> {
                        softly.assertThat(tag.key()).isEqualTo("status");
                        softly.assertThat(tag.value()).isEqualTo("ACTIVE");
                    });
        });
    }

    @Test
    void 태그_변경이_실패하면_외부_연동_예외를_던진다() {
        // given
        given(s3Client.putObjectTagging(any(PutObjectTaggingRequest.class)))
                .willThrow(software.amazon.awssdk.services.s3.model.S3Exception.builder()
                        .message("태그 변경 실패")
                        .build());

        // when & then
        assertThatThrownBy(() -> storage.activate("items/top-abc.avif"))
                .isInstanceOf(CServerErrorException.class);
    }

    @Test
    void 태그를_바꿀_이미지가_만료되어_없으면_400_예외를_던진다() {
        // given
        given(s3Client.putObjectTagging(any(PutObjectTaggingRequest.class)))
                .willThrow(NoSuchKeyException.builder().statusCode(404).message("없는 키").build())
                .willThrow(software.amazon.awssdk.services.s3.model.S3Exception.builder()
                        .statusCode(404)
                        .message("없음")
                        .build());

        // when & then
        for (int attempt = 0; attempt < 2; attempt++) {
            assertThatThrownBy(() -> storage.activate("items/top-abc.avif"))
                    .isInstanceOf(CIllegalArgumentException.class)
                    .satisfies(e -> {
                        CIllegalArgumentException exception = (CIllegalArgumentException) e;
                        assertThat(exception.getErrorDetail()).isEqualTo(ErrorDetail.INVALID_INPUT_VALUE);
                        assertThat(exception.getContext())
                                .containsEntry("reason", "이미지가 만료되었습니다. 다시 올려 주세요")
                                .containsEntry("objectKey", "items/top-abc.avif");
                    });
        }
    }

    @Test
    void 태그_변경이_권한_오류로_실패하면_외부_연동_예외를_던진다() {
        // given
        given(s3Client.putObjectTagging(any(PutObjectTaggingRequest.class)))
                .willThrow(software.amazon.awssdk.services.s3.model.S3Exception.builder()
                        .statusCode(403)
                        .message("권한 없음")
                        .build());

        // when & then
        assertThatThrownBy(() -> storage.activate("items/top-abc.avif"))
                .isInstanceOf(CServerErrorException.class);
    }

    @Test
    void 어드민에서_올린_이미지에_삭제_태그를_붙인다() {
        // given
        String objectKey = "items/top-1b7c0e2a-3f4d-4c5e-8a9b-0c1d2e3f4a5b.avif";
        ArgumentCaptor<PutObjectTaggingRequest> captor = ArgumentCaptor.forClass(PutObjectTaggingRequest.class);

        // when
        storage.markDeleted(ITEMS_URL + objectKey.substring("items/".length()));

        // then
        verify(s3Client).putObjectTagging(captor.capture());
        PutObjectTaggingRequest request = captor.getValue();
        assertSoftly(softly -> {
            softly.assertThat(request.key()).isEqualTo(objectKey);
            softly.assertThat(request.tagging().tagSet())
                    .singleElement()
                    .satisfies(tag -> softly.assertThat(tag.value()).isEqualTo("DELETED"));
        });
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "https://bombom-bomi.s3.ap-northeast-2.amazonaws.com/items/hair-basic-male-1-v2.avif",
            "https://other-bucket.s3.ap-northeast-2.amazonaws.com/items/top-1b7c0e2a-3f4d-4c5e-8a9b-0c1d2e3f4a5b.avif",
            "https://bombom-bomi.s3.ap-northeast-2.amazonaws.com/guides/top-1b7c0e2a-3f4d-4c5e-8a9b-0c1d2e3f4a5b.avif"
    })
    void 시드_이미지나_다른_경로_이미지에는_삭제_태그를_붙이지_않는다(String imageUrl) {
        // when
        storage.markDeleted(imageUrl);

        // then
        verify(s3Client, never()).putObjectTagging(any(PutObjectTaggingRequest.class));
    }

    @Test
    void 삭제_태그를_붙일_이미지가_이미_없으면_넘어간다() {
        // given
        given(s3Client.putObjectTagging(any(PutObjectTaggingRequest.class)))
                .willThrow(NoSuchKeyException.builder().statusCode(404).message("없는 키").build());

        // when & then
        assertThatCode(() -> storage.markDeleted(ITEMS_URL + "top-1b7c0e2a-3f4d-4c5e-8a9b-0c1d2e3f4a5b.avif"))
                .doesNotThrowAnyException();
    }

    @Test
    void 봄이_버킷_items_URL에서_키를_꺼낸다() {
        // when
        String objectKey = storage.toObjectKey(ITEMS_URL + "top-1b7c.avif");

        // then
        assertThat(objectKey).isEqualTo("items/top-1b7c.avif");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "https://other-bucket.s3.ap-northeast-2.amazonaws.com/items/top-1b7c.avif",
            "https://bombom-bomi.s3.us-east-1.amazonaws.com/items/top-1b7c.avif",
            "http://bombom-bomi.s3.ap-northeast-2.amazonaws.com/items/top-1b7c.avif",
            "https://bombom-bomi.s3.ap-northeast-2.amazonaws.com/badges/top-1b7c.avif",
            "https://bombom-bomi.s3.ap-northeast-2.amazonaws.com/items/",
            "https://bombom-bomi.s3.ap-northeast-2.amazonaws.com/items/old/top-1b7c.avif",
            "https://bombom-bomi.s3.ap-northeast-2.amazonaws.com/items/top-1b7c.avif?versionId=1",
            "https://cdn.bombom.me/items/top-1b7c.avif"
    })
    void 봄이_버킷_items_바로_아래가_아닌_URL은_거절한다(String imageUrl) {
        // when & then
        assertThatThrownBy(() -> storage.toObjectKey(imageUrl))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.INVALID_INPUT_VALUE);
    }
}
