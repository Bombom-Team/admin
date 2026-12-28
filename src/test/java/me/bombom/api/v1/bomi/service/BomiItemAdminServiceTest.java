package me.bombom.api.v1.bomi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.SoftAssertions.assertSoftly;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import io.awspring.cloud.s3.S3Template;
import java.io.IOException;
import java.io.InputStream;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import me.bombom.api.v1.bomi.domain.BomiImageRole;
import me.bombom.api.v1.bomi.domain.BomiItem;
import me.bombom.api.v1.bomi.domain.BomiItemImage;
import me.bombom.api.v1.bomi.domain.BomiPose;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import me.bombom.api.v1.bomi.dto.request.CreateBomiItemRequest;
import me.bombom.api.v1.bomi.dto.request.CreateBomiItemRequest.Layer;
import me.bombom.api.v1.bomi.dto.request.RenameBomiItemRequest;
import me.bombom.api.v1.bomi.dto.response.BomiImageUploadResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemResponse;
import me.bombom.api.v1.bomi.repository.BomiItemImageRepository;
import me.bombom.api.v1.bomi.repository.BomiItemRepository;
import me.bombom.api.v1.common.config.QuerydslConfig;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.CServerErrorException;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.file.dto.StoredFile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.services.s3.S3Client;

@DataJpaTest
@AutoConfigureTestDatabase(replace = Replace.NONE)
@Import({BomiItemAdminService.class, BomiAvifValidator.class, QuerydslConfig.class})
class BomiItemAdminServiceTest {

    private static final String S3_URL = "https://bombom-bomi.s3.ap-northeast-2.amazonaws.com/";

    /**
     * URL → 키 변환은 S3를 부르지 않는 규칙이라, mock 저장소의 toObjectKey가 실제 구현을 따르게 한다.
     */
    private final BomiImageStorage urlRules = new BomiImageStorage(
            mock(S3Template.class),
            mock(S3Client.class),
            "bombom-bomi",
            "ap-northeast-2"
    );

    @Autowired
    private BomiItemAdminService bomiItemAdminService;

    @Autowired
    private BomiItemRepository bomiItemRepository;

    @Autowired
    private BomiItemImageRepository bomiItemImageRepository;

    @MockitoBean
    private BomiImageStorage bomiImageStorage;

    private byte[] avif;

    @BeforeEach
    void setUp() throws IOException {
        try (InputStream inputStream = getClass().getResourceAsStream("/bomi/grid-900x1230.avif")) {
            avif = inputStream.readAllBytes();
        }
        AtomicInteger sequence = new AtomicInteger();
        given(bomiImageStorage.upload(any(BomiSlot.class), any(byte[].class))).willAnswer(invocation -> {
            String key = "items/" + invocation.getArgument(0, BomiSlot.class).name().toLowerCase() + "-"
                    + sequence.incrementAndGet() + ".avif";
            return new StoredFile(key, S3_URL + key);
        });
        given(bomiImageStorage.toObjectKey(any())).willAnswer(invocation -> urlRules.toObjectKey(invocation.getArgument(0)));
    }

    @Test
    void 이미지를_모두_검사한_뒤_슬롯으로_올리고_요청_순서대로_URL을_준다() {
        // when
        BomiImageUploadResponse response = bomiItemAdminService.uploadImages(BomiSlot.TOP, images(3));

        // then
        assertThat(response.imageUrls()).containsExactly(
                S3_URL + "items/top-1.avif",
                S3_URL + "items/top-2.avif",
                S3_URL + "items/top-3.avif"
        );
        verify(bomiImageStorage, times(3)).upload(eq(BomiSlot.TOP), any(byte[].class));
    }

    @Test
    void AVIF가_아닌_이미지가_섞이면_아무것도_올리지_않는다() {
        // given
        List<MultipartFile> files = List.of(
                image(avif),
                new MockMultipartFile("images", "sleeve.png", "image/png", new byte[] {(byte) 0x89, 'P', 'N', 'G'})
        );

        // when & then
        assertThatThrownBy(() -> bomiItemAdminService.uploadImages(BomiSlot.TOP, files))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.INVALID_INPUT_VALUE);
        verify(bomiImageStorage, never()).upload(any(), any());
    }

    @Test
    void 이미지가_없거나_4개를_넘으면_올리지_않는다() {
        assertUploadRejected(BomiSlot.TOP, null, "레이어(이미지)는 1~4개여야 합니다");
        assertUploadRejected(BomiSlot.TOP, images(0), "레이어(이미지)는 1~4개여야 합니다");
        assertUploadRejected(BomiSlot.TOP, images(5), "레이어(이미지)는 1~4개여야 합니다");
    }

    @Test
    void 맨몸_슬롯_이미지는_올리지_않는다() {
        assertUploadRejected(BomiSlot.BODY, images(1), "맨몸(BODY)은 착용 슬롯이 아니라 아이템을 추가할 수 없습니다");
    }

    @Test
    void 아이템을_추가하면_이미지를_활성화하고_공개_상태로_슬롯의_맨_뒤_순서를_받아_STANDING_이미지를_저장한다() {
        // given
        saveItem(BomiSlot.TOP, 1);
        saveItem(BomiSlot.TOP, 3);
        saveItem(BomiSlot.HEAD, 7);
        CreateBomiItemRequest request = request(
                "  주황 후드  ",
                BomiSlot.TOP,
                true,
                layer("top-sleeve.avif", 40, BomiImageRole.BASE),
                layer("top-body.avif", 30, BomiImageRole.BASE)
        );

        // when
        BomiItemResponse response = bomiItemAdminService.createItem(request);

        // then
        BomiItem item = bomiItemRepository.findById(response.id()).orElseThrow();
        List<BomiItemImage> itemImages = bomiItemImageRepository.findAll()
                .stream()
                .filter(image -> image.getItemId().equals(item.getId()))
                .sorted(Comparator.comparing(BomiItemImage::getId))
                .toList();
        assertSoftly(softly -> {
            softly.assertThat(item.getName()).isEqualTo("주황 후드");
            softly.assertThat(item.getSlot()).isEqualTo(BomiSlot.TOP);
            softly.assertThat(item.isBasic()).isTrue();
            softly.assertThat(item.isDefault()).isFalse();
            softly.assertThat(item.isVisible()).isTrue();
            softly.assertThat(item.getDisplayOrder()).isEqualTo(4);
            softly.assertThat(itemImages)
                    .extracting(
                            BomiItemImage::getPose,
                            BomiItemImage::getRole,
                            BomiItemImage::getZIndex,
                            BomiItemImage::getImageUrl
                    )
                    .containsExactly(
                            tuple(BomiPose.STANDING, BomiImageRole.BASE, 40, S3_URL + "items/top-sleeve.avif"),
                            tuple(BomiPose.STANDING, BomiImageRole.BASE, 30, S3_URL + "items/top-body.avif")
                    );
            softly.assertThat(response.name()).isEqualTo("주황 후드");
            softly.assertThat(response.isVisible()).isTrue();
            softly.assertThat(response.displayOrder()).isEqualTo(4);
            softly.assertThat(response.ownerCount()).isZero();
            softly.assertThat(response.previewImageUrls())
                    .containsExactly(S3_URL + "items/top-body.avif", S3_URL + "items/top-sleeve.avif");
        });
        verify(bomiImageStorage).activate("items/top-sleeve.avif");
        verify(bomiImageStorage).activate("items/top-body.avif");
    }

    @Test
    void 슬롯의_첫_아이템이면_표시_순서는_1이다() {
        // given
        saveItem(BomiSlot.TOP, 5);
        CreateBomiItemRequest request = request("별 머리띠", BomiSlot.HEAD, false, layer("head.avif", 80, BomiImageRole.BASE));

        // when
        BomiItemResponse response = bomiItemAdminService.createItem(request);

        // then
        assertSoftly(softly -> {
            softly.assertThat(response.displayOrder()).isEqualTo(1);
            softly.assertThat(response.isBasic()).isFalse();
            softly.assertThat(response.slot()).isEqualTo(BomiSlot.HEAD);
        });
    }

    @Test
    void 표정은_BASE와_BLINK를_함께_올릴_수_있고_대표_이미지는_BASE만_준다() {
        // given
        CreateBomiItemRequest request = request(
                "웃는 얼굴",
                BomiSlot.FACE,
                true,
                layer("face-blink.avif", 61, BomiImageRole.BLINK),
                layer("face.avif", 60, BomiImageRole.BASE)
        );

        // when
        BomiItemResponse response = bomiItemAdminService.createItem(request);

        // then
        assertThat(response.previewImageUrls()).containsExactly(S3_URL + "items/face.avif");
    }

    @Test
    void 이미지_활성화가_실패하면_아이템을_저장하지_않고_예외를_다시_던진다() {
        // given
        CServerErrorException taggingFailure = new CServerErrorException(ErrorDetail.EXTERNAL_API_ERROR);
        willThrow(taggingFailure).given(bomiImageStorage).activate("items/top-sleeve.avif");
        CreateBomiItemRequest request = request(
                "후드",
                BomiSlot.TOP,
                true,
                layer("top-body.avif", 30, BomiImageRole.BASE),
                layer("top-sleeve.avif", 40, BomiImageRole.BASE)
        );

        // when & then
        assertThatThrownBy(() -> bomiItemAdminService.createItem(request)).isSameAs(taggingFailure);
        assertThat(bomiItemRepository.count()).isZero();
        assertThat(bomiItemImageRepository.count()).isZero();
    }

    @Test
    void 다른_버킷이나_경로의_이미지_URL이면_거절한다() {
        assertCreateRejected(
                new CreateBomiItemRequest("후드", BomiSlot.TOP, true, List.of(
                        new Layer("https://other-bucket.s3.ap-northeast-2.amazonaws.com/items/top.avif", 30, BomiImageRole.BASE)
                )),
                "봄이 이미지 버킷의 items/ 경로 URL이 아닙니다"
        );
        assertCreateRejected(
                new CreateBomiItemRequest("후드", BomiSlot.TOP, true, List.of(
                        new Layer(S3_URL + "badges/top.avif", 30, BomiImageRole.BASE)
                )),
                "봄이 이미지 버킷의 items/ 경로 URL이 아닙니다"
        );
    }

    @Test
    void 레이어끼리_이미지_URL이_겹치면_거절한다() {
        assertCreateRejected(
                request("후드", BomiSlot.TOP, true, layer("top.avif", 30, BomiImageRole.BASE), layer("top.avif", 40, BomiImageRole.BASE)),
                "한 아이템 안에서 같은 이미지를 두 레이어에 쓸 수 없습니다"
        );
    }

    @Test
    void 이름이_공백뿐이면_거절한다() {
        assertCreateRejected(
                request("   ", BomiSlot.TOP, true, layer("top.avif", 30, BomiImageRole.BASE)),
                "아이템 이름은 앞뒤 공백을 빼고 1~50자여야 합니다"
        );
    }

    @Test
    void 이름이_앞뒤_공백을_빼고_50자를_넘으면_거절한다() {
        assertCreateRejected(
                request("가".repeat(51), BomiSlot.TOP, true, layer("top.avif", 30, BomiImageRole.BASE)),
                "아이템 이름은 앞뒤 공백을 빼고 1~50자여야 합니다"
        );
    }

    @Test
    void 이름이_앞뒤_공백을_빼고_50자면_추가한다() {
        // given
        CreateBomiItemRequest request = request(" " + "가".repeat(50) + " ", BomiSlot.TOP, true, layer("top.avif", 30, BomiImageRole.BASE));

        // when
        BomiItemResponse response = bomiItemAdminService.createItem(request);

        // then
        assertThat(response.name()).isEqualTo("가".repeat(50));
    }

    @Test
    void 맨몸_슬롯은_거절한다() {
        assertCreateRejected(
                request("맨몸", BomiSlot.BODY, true, layer("body.avif", 7, BomiImageRole.BASE)),
                "맨몸(BODY)은 착용 슬롯이 아니라 아이템을 추가할 수 없습니다"
        );
    }

    @Test
    void 레이어가_없으면_거절한다() {
        assertCreateRejected(request("빈 상의", BomiSlot.TOP, true), "레이어(이미지)는 1~4개여야 합니다");
    }

    @Test
    void 레이어가_4개를_넘으면_거절한다() {
        assertCreateRejected(
                request(
                        "겹겹 상의",
                        BomiSlot.TOP,
                        true,
                        layer("top-1.avif", 30, BomiImageRole.BASE),
                        layer("top-2.avif", 31, BomiImageRole.BASE),
                        layer("top-3.avif", 32, BomiImageRole.BASE),
                        layer("top-4.avif", 33, BomiImageRole.BASE),
                        layer("top-5.avif", 34, BomiImageRole.BASE)
                ),
                "레이어(이미지)는 1~4개여야 합니다"
        );
    }

    @Test
    void 한_아이템_안에서_zIndex가_겹치면_거절한다() {
        assertCreateRejected(
                request("후드", BomiSlot.TOP, true, layer("top-1.avif", 30, BomiImageRole.BASE), layer("top-2.avif", 30, BomiImageRole.BASE)),
                "한 아이템 안에서 zIndex가 겹칠 수 없습니다"
        );
    }

    @Test
    void 표정이_아닌_슬롯에_BLINK를_올리면_거절한다() {
        assertCreateRejected(
                request("반짝 후드", BomiSlot.TOP, true, layer("top-1.avif", 30, BomiImageRole.BASE), layer("top-2.avif", 31, BomiImageRole.BLINK)),
                "깜빡임(BLINK) 이미지는 표정(FACE) 슬롯에만 올릴 수 있습니다"
        );
    }

    @Test
    void BASE_이미지가_없으면_거절한다() {
        assertCreateRejected(
                request("깜빡 표정", BomiSlot.FACE, true, layer("face-blink.avif", 61, BomiImageRole.BLINK)),
                "기본(BASE) 이미지가 하나 이상 있어야 합니다"
        );
    }

    @Test
    void 필수_슬롯에_특별_아이템을_추가하면_거절한다() {
        assertCreateRejected(
                request("VIP 후드", BomiSlot.TOP, false, layer("top.avif", 30, BomiImageRole.BASE)),
                "특별 아이템(isBasic=false)은 선택 슬롯(HEAD·NECK·BACK)에만 추가할 수 있습니다"
        );
    }

    @Test
    void 이름을_앞뒤_공백을_빼고_바꾼다() {
        // given
        BomiItem medal = saveItem(BomiSlot.NECK, 2);

        // when
        bomiItemAdminService.renameItem(medal.getId(), new RenameBomiItemRequest("  금메달  "));

        // then
        assertThat(bomiItemRepository.findById(medal.getId()).orElseThrow().getName()).isEqualTo("금메달");
    }

    @Test
    void 기본_아이템과_맨몸도_이름을_바꿀_수_있다() {
        // given
        BomiItem body = bomiItemRepository.save(BomiItem.builder()
                .name("맨몸")
                .slot(BomiSlot.BODY)
                .isBasic(true)
                .isDefault(true)
                .displayOrder(1)
                .build());

        // when
        bomiItemAdminService.renameItem(body.getId(), new RenameBomiItemRequest("기본 봄이"));

        // then
        assertThat(bomiItemRepository.findById(body.getId()).orElseThrow().getName()).isEqualTo("기본 봄이");
    }

    @Test
    void 바꿀_이름이_공백뿐이거나_50자를_넘으면_거절한다() {
        // given
        BomiItem item = saveItem(BomiSlot.TOP, 1);

        // when & then
        for (String name : List.of("   ", "가".repeat(51))) {
            assertThatThrownBy(() -> bomiItemAdminService.renameItem(item.getId(), new RenameBomiItemRequest(name)))
                    .isInstanceOf(CIllegalArgumentException.class)
                    .satisfies(e -> assertThat(((CIllegalArgumentException) e).getContext())
                            .containsEntry("reason", "아이템 이름은 앞뒤 공백을 빼고 1~50자여야 합니다"));
        }
        assertThat(bomiItemRepository.findById(item.getId()).orElseThrow().getName()).isEqualTo("기존 아이템");
    }

    @Test
    void 없는_아이템의_이름을_바꾸면_예외가_발생한다() {
        // when & then
        assertThatThrownBy(() -> bomiItemAdminService.renameItem(999L, new RenameBomiItemRequest("금메달")))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.ENTITY_NOT_FOUND);
    }

    private void assertUploadRejected(BomiSlot slot, List<MultipartFile> files, String reason) {
        assertThatThrownBy(() -> bomiItemAdminService.uploadImages(slot, files))
                .isInstanceOf(CIllegalArgumentException.class)
                .satisfies(e -> assertThat(((CIllegalArgumentException) e).getContext()).containsEntry("reason", reason));
        verify(bomiImageStorage, never()).upload(any(), any());
    }

    private void assertCreateRejected(CreateBomiItemRequest request, String reason) {
        assertThatThrownBy(() -> bomiItemAdminService.createItem(request))
                .isInstanceOf(CIllegalArgumentException.class)
                .satisfies(e -> {
                    CIllegalArgumentException exception = (CIllegalArgumentException) e;
                    assertThat(exception.getErrorDetail()).isEqualTo(ErrorDetail.INVALID_INPUT_VALUE);
                    assertThat(exception.getContext()).containsEntry("reason", reason);
                });
        verify(bomiImageStorage, never()).activate(anyString());
        assertThat(bomiItemRepository.count()).isZero();
    }

    private CreateBomiItemRequest request(String name, BomiSlot slot, boolean isBasic, Layer... layers) {
        return new CreateBomiItemRequest(name, slot, isBasic, List.of(layers));
    }

    private Layer layer(String fileName, int zIndex, BomiImageRole role) {
        return new Layer(S3_URL + "items/" + fileName, zIndex, role);
    }

    private List<MultipartFile> images(int count) {
        return IntStream.range(0, count)
                .mapToObj(index -> image(avif))
                .toList();
    }

    private MultipartFile image(byte[] content) {
        return new MockMultipartFile("images", "layer.avif", "image/avif", content);
    }

    private BomiItem saveItem(BomiSlot slot, int displayOrder) {
        return bomiItemRepository.save(BomiItem.builder()
                .name("기존 아이템")
                .slot(slot)
                .isBasic(true)
                .isDefault(false)
                .displayOrder(displayOrder)
                .build());
    }
}
