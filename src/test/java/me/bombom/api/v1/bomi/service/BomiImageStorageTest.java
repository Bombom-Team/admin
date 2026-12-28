package me.bombom.api.v1.bomi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import io.awspring.cloud.s3.ObjectMetadata;
import io.awspring.cloud.s3.S3Exception;
import io.awspring.cloud.s3.S3Template;
import java.io.IOException;
import java.io.InputStream;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import me.bombom.api.v1.common.exception.CServerErrorException;
import me.bombom.api.v1.file.dto.StoredFile;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class BomiImageStorageTest {

    private static final String BUCKET = "bombom-bomi";
    private static final String REGION = "ap-northeast-2";

    private final S3Template s3Template = mock(S3Template.class);
    private final BomiImageStorage storage = new BomiImageStorage(s3Template, BUCKET, REGION);

    @Test
    void 슬롯_소문자와_UUID로_키를_만들어_AVIF_메타데이터와_함께_그대로_올리고_S3_공개_URL을_준다() throws IOException {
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
        assertSoftly(softly -> {
            softly.assertThat(objectKey).matches("items/head-[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.avif");
            softly.assertThat(uploaded).containsExactly(content);
            softly.assertThat(metadataCaptor.getValue().getContentType()).isEqualTo("image/avif");
            softly.assertThat(metadataCaptor.getValue().getCacheControl())
                    .isEqualTo("public, max-age=31536000, immutable");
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
    void 키로_이미지를_지운다() {
        // when
        storage.delete("items/top-abc.avif");

        // then
        verify(s3Template).deleteObject(BUCKET, "items/top-abc.avif");
    }

    @Test
    void 삭제가_실패하면_외부_연동_예외를_던진다() {
        // given
        willThrow(new S3Exception("삭제 실패", new RuntimeException()))
                .given(s3Template)
                .deleteObject(BUCKET, "items/top-abc.avif");

        // when & then
        assertThatThrownBy(() -> storage.delete("items/top-abc.avif"))
                .isInstanceOf(CServerErrorException.class);
    }
}
