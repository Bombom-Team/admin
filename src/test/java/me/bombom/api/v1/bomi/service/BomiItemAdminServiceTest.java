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
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import me.bombom.api.v1.bomi.domain.Bomi;
import me.bombom.api.v1.bomi.domain.BomiImageRole;
import me.bombom.api.v1.bomi.domain.BomiItem;
import me.bombom.api.v1.bomi.domain.BomiItemImage;
import me.bombom.api.v1.bomi.domain.BomiItemOwnership;
import me.bombom.api.v1.bomi.domain.BomiLook;
import me.bombom.api.v1.bomi.domain.BomiPose;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import me.bombom.api.v1.bomi.dto.request.BomiItemOrderRequest;
import me.bombom.api.v1.bomi.dto.request.ChangeBomiItemVisibilityRequest;
import me.bombom.api.v1.bomi.dto.request.CreateBomiItemRequest;
import me.bombom.api.v1.bomi.dto.request.CreateBomiItemRequest.Layer;
import me.bombom.api.v1.bomi.dto.request.RenameBomiItemRequest;
import me.bombom.api.v1.bomi.dto.response.BomiImageUploadResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemVisibilityResponse;
import me.bombom.api.v1.bomi.repository.BomiItemImageRepository;
import me.bombom.api.v1.bomi.repository.BomiItemOwnershipRepository;
import me.bombom.api.v1.bomi.repository.BomiItemRepository;
import me.bombom.api.v1.bomi.repository.BomiRepository;
import me.bombom.api.v1.common.config.QuerydslConfig;
import me.bombom.api.v1.common.config.TimeConfig;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.CServerErrorException;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.file.dto.StoredFile;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.member.fixture.MemberFixture;
import me.bombom.api.v1.member.repository.MemberRepository;
import org.junit.jupiter.api.AfterEach;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import me.bombom.api.v1.common.config.datasource.DataSourceContextHolder;
import me.bombom.api.v1.bomi.dto.request.ChangeBomiItemBasicRequest;
import me.bombom.api.v1.bomi.dto.request.SaveBomiUnlockConditionRequest;
import me.bombom.api.v1.bomi.dto.response.SaveBomiUnlockConditionResponse;
import me.bombom.api.v1.bomi.domain.BomiContinueReading;
import me.bombom.api.v1.bomi.domain.BomiItemUnlockCondition;
import me.bombom.api.v1.bomi.domain.BomiUnlockType;
import me.bombom.api.v1.bomi.repository.BomiContinueReadingRepository;
import me.bombom.api.v1.bomi.repository.BomiItemUnlockConditionRepository;
import me.bombom.api.v1.bomi.repository.BomiItemUnlockRepository;
import me.bombom.api.v1.bomi.service.unlock.ChallengeCompleteUnlockBackfill;
import me.bombom.api.v1.bomi.service.unlock.ChallengeJoinUnlockBackfill;
import me.bombom.api.v1.bomi.service.unlock.SecretUnlockBackfill;
import me.bombom.api.v1.bomi.service.unlock.StreakDaysUnlockBackfill;
import me.bombom.api.v1.bomi.dto.response.BomiItemBasicResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemDeleteResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.services.s3.S3Client;

@DataJpaTest
@RecordApplicationEvents
@AutoConfigureTestDatabase(replace = Replace.NONE)
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:bomi_item_admin;MODE=MySQL;DB_CLOSE_DELAY=-1")
@Import({
        BomiItemAdminService.class,
        BomiAvifValidator.class,
        BomiRedresser.class,
        BomiUnlockBackfillService.class,
        StreakDaysUnlockBackfill.class,
        ChallengeJoinUnlockBackfill.class,
        ChallengeCompleteUnlockBackfill.class,
        SecretUnlockBackfill.class,
        QuerydslConfig.class,
        TimeConfig.class
})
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

    @Autowired
    private BomiItemOwnershipRepository bomiItemOwnershipRepository;

    @Autowired
    private BomiRepository bomiRepository;

    @Autowired
    private MemberRepository memberRepository;

    @MockitoBean
    private BomiImageStorage bomiImageStorage;

    @Autowired
    private BomiItemUnlockConditionRepository bomiItemUnlockConditionRepository;

    @Autowired
    private BomiItemUnlockRepository bomiItemUnlockRepository;

    @Autowired
    private BomiContinueReadingRepository bomiContinueReadingRepository;

    @Autowired
    private ApplicationEvents applicationEvents;

    private byte[] avif;

    @AfterEach
    void clearDataSourceContext() {
        DataSourceContextHolder.clear();
    }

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
    void 만료된_이미지로_추가하면_아이템을_저장하지_않고_400_예외를_던진다() {
        // given
        CIllegalArgumentException expired = new CIllegalArgumentException(ErrorDetail.INVALID_INPUT_VALUE)
                .addContext("reason", "이미지가 만료되었습니다. 다시 올려 주세요");
        willThrow(expired).given(bomiImageStorage).activate("items/top-sleeve.avif");
        CreateBomiItemRequest request = request(
                "후드",
                BomiSlot.TOP,
                true,
                layer("top-body.avif", 30, BomiImageRole.BASE),
                layer("top-sleeve.avif", 40, BomiImageRole.BASE)
        );

        // when & then
        assertThatThrownBy(() -> bomiItemAdminService.createItem(request)).isSameAs(expired);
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
    void 필수_슬롯에도_특별_아이템을_추가한다() {
        // given
        CreateBomiItemRequest request = request("무지개 머리", BomiSlot.HAIR, false, layer("hair.avif", 50, BomiImageRole.BASE));

        // when
        BomiItemResponse response = bomiItemAdminService.createItem(request);

        // then
        assertSoftly(softly -> {
            softly.assertThat(response.isBasic()).isFalse();
            softly.assertThat(response.slot()).isEqualTo(BomiSlot.HAIR);
        });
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
                .isVisible(true)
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

    @Test
    void 착용_인원은_아이템_슬롯의_컬럼만_센다() {
        // given
        BomiItem hoodie = saveItem("후드", BomiSlot.TOP, true, false);
        BomiItem sweater = saveItem("스웨터", BomiSlot.TOP, true, true);
        saveBomi("후드1", look(hoodie.getId(), null, null));
        saveBomi("후드2", look(hoodie.getId(), null, null));
        saveBomi("스웨터", look(sweater.getId(), null, null));
        saveBomi("목에만_같은_id", look(sweater.getId(), hoodie.getId(), null));

        // when
        long wearerCount = bomiItemAdminService.getWearerCount(hoodie.getId()).wearerCount();

        // then
        assertThat(wearerCount).isEqualTo(2);
    }

    @Test
    void 맨몸의_착용_인원은_0이다() {
        // given
        BomiItem body = saveItem("맨몸", BomiSlot.BODY, true, true);
        saveBomi("회원", look(1L, body.getId(), body.getId()));

        // when & then
        assertThat(bomiItemAdminService.getWearerCount(body.getId()).wearerCount()).isZero();
    }

    @Test
    void 없는_아이템의_착용_인원을_조회하면_예외가_발생한다() {
        // when & then
        assertThatThrownBy(() -> bomiItemAdminService.getWearerCount(999L))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.ENTITY_NOT_FOUND);
    }

    @Test
    void 필수_슬롯_아이템을_비공개로_바꾸면_입은_회원만_기본_아이템으로_갈아입히고_보유는_남긴다() {
        // given
        BomiItem defaultTop = saveItem("기본 스웨터", BomiSlot.TOP, true, true);
        BomiItem hoodie = saveItem("후드", BomiSlot.TOP, true, false);
        BomiItem medal = saveItem("메달", BomiSlot.NECK, false, false);
        Bomi first = saveBomi("후드1", look(hoodie.getId(), medal.getId(), null));
        Bomi second = saveBomi("후드2", look(hoodie.getId(), null, null));
        Bomi other = saveBomi("스웨터", look(defaultTop.getId(), null, null));
        own(first.getMemberId(), hoodie);
        LocalDateTime firstUpdatedAt = first.getUpdatedAt();

        // when
        BomiItemVisibilityResponse response = bomiItemAdminService.changeVisibility(
                hoodie.getId(),
                new ChangeBomiItemVisibilityRequest(false)
        );

        // then
        Bomi redressedFirst = bomiRepository.findById(first.getId()).orElseThrow();
        assertSoftly(softly -> {
            softly.assertThat(response.isVisible()).isFalse();
            softly.assertThat(response.redressedCount()).isEqualTo(2);
            softly.assertThat(bomiItemRepository.findById(hoodie.getId()).orElseThrow().isVisible()).isFalse();
            softly.assertThat(redressedFirst.getLook().getTopItemId()).isEqualTo(defaultTop.getId());
            softly.assertThat(redressedFirst.getLook().getNeckItemId()).isEqualTo(medal.getId());
            softly.assertThat(redressedFirst.getUpdatedAt()).isAfter(firstUpdatedAt);
            softly.assertThat(bomiRepository.findById(second.getId()).orElseThrow().getLook().getTopItemId())
                    .isEqualTo(defaultTop.getId());
            softly.assertThat(bomiRepository.findById(other.getId()).orElseThrow().getLook().getTopItemId())
                    .isEqualTo(defaultTop.getId());
            softly.assertThat(bomiItemOwnershipRepository.count()).isEqualTo(1);
        });
    }

    @Test
    void 선택_슬롯_아이템을_비공개로_바꾸면_그_슬롯만_비운다() {
        // given
        BomiItem medal = saveItem("메달", BomiSlot.NECK, false, false);
        BomiItem crown = saveItem("왕관", BomiSlot.HEAD, false, false);
        Bomi first = saveBomi("메달1", look(5L, medal.getId(), crown.getId()));
        Bomi second = saveBomi("메달2", look(5L, medal.getId(), null));
        Bomi other = saveBomi("왕관만", look(5L, null, crown.getId()));
        own(first.getMemberId(), medal);
        own(second.getMemberId(), medal);

        // when
        BomiItemVisibilityResponse response = bomiItemAdminService.changeVisibility(
                medal.getId(),
                new ChangeBomiItemVisibilityRequest(false)
        );

        // then
        Bomi redressedFirst = bomiRepository.findById(first.getId()).orElseThrow();
        assertSoftly(softly -> {
            softly.assertThat(response.redressedCount()).isEqualTo(2);
            softly.assertThat(redressedFirst.getLook().getNeckItemId()).isNull();
            softly.assertThat(redressedFirst.getLook().getHeadItemId()).isEqualTo(crown.getId());
            softly.assertThat(redressedFirst.getLook().getTopItemId()).isEqualTo(5L);
            softly.assertThat(bomiRepository.findById(second.getId()).orElseThrow().getLook().getNeckItemId()).isNull();
            softly.assertThat(bomiRepository.findById(other.getId()).orElseThrow().getLook().getHeadItemId())
                    .isEqualTo(crown.getId());
            softly.assertThat(bomiItemOwnershipRepository.count()).isEqualTo(2);
        });
    }

    @Test
    void 기본_아이템과_맨몸은_비공개로_바꿀_수_없다() {
        // given
        BomiItem defaultTop = saveItem("기본 스웨터", BomiSlot.TOP, true, true);
        BomiItem body = saveItem("맨몸", BomiSlot.BODY, true, false);

        // when & then
        for (BomiItem item : List.of(defaultTop, body)) {
            assertThatThrownBy(() -> bomiItemAdminService.changeVisibility(
                    item.getId(),
                    new ChangeBomiItemVisibilityRequest(false)
            ))
                    .isInstanceOf(CIllegalArgumentException.class)
                    .satisfies(e -> assertThat(((CIllegalArgumentException) e).getContext())
                            .containsEntry("reason", "기본 아이템과 맨몸(BODY)은 비공개로 바꿀 수 없습니다"));
            assertThat(bomiItemRepository.findById(item.getId()).orElseThrow().isVisible()).isTrue();
        }
    }

    @Test
    void 필수_슬롯에_공개된_기본_아이템이_없으면_서버_오류다() {
        // given
        BomiItem hoodie = saveItem("후드", BomiSlot.TOP, true, false);

        // when & then
        assertThatThrownBy(() -> bomiItemAdminService.changeVisibility(
                hoodie.getId(),
                new ChangeBomiItemVisibilityRequest(false)
        ))
                .isInstanceOf(CServerErrorException.class);
    }

    @Test
    void 없는_아이템의_공개_여부를_바꾸면_예외가_발생한다() {
        // when & then
        assertThatThrownBy(() -> bomiItemAdminService.changeVisibility(999L, new ChangeBomiItemVisibilityRequest(true)))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.ENTITY_NOT_FOUND);
    }

    @Test
    void 비공개_아이템을_공개로_되돌리면_갈아입히지_않는다() {
        // given
        BomiItem medal = bomiItemRepository.save(BomiItem.builder()
                .name("메달")
                .slot(BomiSlot.NECK)
                .isBasic(false)
                .isDefault(false)
                .isVisible(false)
                .displayOrder(1)
                .build());
        BomiItem visibleCrown = saveItem("왕관", BomiSlot.HEAD, false, false);

        // when
        BomiItemVisibilityResponse hidden = bomiItemAdminService.changeVisibility(
                medal.getId(),
                new ChangeBomiItemVisibilityRequest(true)
        );
        BomiItemVisibilityResponse alreadyVisible = bomiItemAdminService.changeVisibility(
                visibleCrown.getId(),
                new ChangeBomiItemVisibilityRequest(true)
        );

        // then
        assertSoftly(softly -> {
            softly.assertThat(hidden.isVisible()).isTrue();
            softly.assertThat(hidden.redressedCount()).isZero();
            softly.assertThat(bomiItemRepository.findById(medal.getId()).orElseThrow().isVisible()).isTrue();
            softly.assertThat(alreadyVisible.isVisible()).isTrue();
            softly.assertThat(alreadyVisible.redressedCount()).isZero();
        });
    }

    @Test
    void 순서를_바꾸면_비공개를_포함한_슬롯_아이템을_요청_순서대로_1부터_다시_매긴다() {
        // given
        BomiItem first = saveItem(BomiSlot.TOP, 1);
        BomiItem hidden = saveHiddenItem(BomiSlot.TOP, 2);
        BomiItem third = saveItem(BomiSlot.TOP, 5);
        BomiItem medal = saveItem(BomiSlot.NECK, 1);

        // when
        bomiItemAdminService.reorderItems(new BomiItemOrderRequest(
                BomiSlot.TOP,
                List.of(third.getId(), first.getId(), hidden.getId())
        ));

        // then
        assertSoftly(softly -> {
            softly.assertThat(displayOrderOf(third)).isEqualTo(1);
            softly.assertThat(displayOrderOf(first)).isEqualTo(2);
            softly.assertThat(displayOrderOf(hidden)).isEqualTo(3);
            softly.assertThat(displayOrderOf(medal)).isEqualTo(1);
        });
    }

    @Test
    void 순서_목록이_슬롯의_아이템과_다르면_거절하고_순서를_그대로_둔다() {
        // given
        BomiItem first = saveItem(BomiSlot.TOP, 1);
        BomiItem hidden = saveHiddenItem(BomiSlot.TOP, 2);
        BomiItem medal = saveItem(BomiSlot.NECK, 1);
        List<List<Long>> wrongOrders = List.of(
                List.of(first.getId()),
                List.of(first.getId(), hidden.getId(), 999L),
                List.of(first.getId(), first.getId()),
                List.of(first.getId(), hidden.getId(), hidden.getId()),
                List.of(first.getId(), medal.getId())
        );

        // when & then
        for (List<Long> itemIds : wrongOrders) {
            assertThatThrownBy(() -> bomiItemAdminService.reorderItems(new BomiItemOrderRequest(BomiSlot.TOP, itemIds)))
                    .isInstanceOf(CIllegalArgumentException.class)
                    .satisfies(e -> assertThat(((CIllegalArgumentException) e).getContext())
                            .containsEntry("reason", "슬롯의 아이템 목록이 바뀌었습니다. 새로고침 후 다시 시도해 주세요"));
        }
        assertThat(displayOrderOf(first)).isEqualTo(1);
        assertThat(displayOrderOf(hidden)).isEqualTo(2);
    }

    @Test
    void 맨몸_슬롯은_순서를_바꿀_수_없다() {
        // given
        BomiItem body = saveItem(BomiSlot.BODY, 1);

        // when & then
        assertThatThrownBy(() -> bomiItemAdminService.reorderItems(new BomiItemOrderRequest(
                BomiSlot.BODY,
                List.of(body.getId())
        )))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.INVALID_INPUT_VALUE);
    }

    @Test
    void 아이템을_추가하면_응답에_BASE와_BLINK_레이어를_zIndex_순으로_준다() {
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
        assertThat(response.images())
                .extracting(BomiItemResponse.Image::imageUrl, BomiItemResponse.Image::zIndex, BomiItemResponse.Image::role)
                .containsExactly(
                        tuple(S3_URL + "items/face.avif", 60, BomiImageRole.BASE),
                        tuple(S3_URL + "items/face-blink.avif", 61, BomiImageRole.BLINK)
                );
    }

    @Test
    void 아이템을_삭제하면_입은_회원을_갈아입히고_보유와_이미지와_아이템을_지운다() {
        // given
        BomiItem defaultTop = saveItem("기본 스웨터", BomiSlot.TOP, true, true);
        BomiItem hoodie = saveItem("VIP 후드", BomiSlot.TOP, false, false);
        saveImage(hoodie, "items/top-11111111-1111-1111-1111-111111111111.avif");
        Bomi wearer = saveBomi("후드", look(hoodie.getId(), null, null));
        Bomi other = saveBomi("스웨터", look(defaultTop.getId(), null, null));
        own(wearer.getMemberId(), hoodie);
        own(other.getMemberId(), hoodie);

        // when
        BomiItemDeleteResponse response = bomiItemAdminService.deleteItem(hoodie.getId());

        // then
        assertSoftly(softly -> {
            softly.assertThat(response.redressedCount()).isEqualTo(1);
            softly.assertThat(response.revokedOwnerCount()).isEqualTo(2);
            softly.assertThat(bomiItemRepository.findById(hoodie.getId())).isEmpty();
            softly.assertThat(bomiItemImageRepository.findAllByItemId(hoodie.getId())).isEmpty();
            softly.assertThat(bomiItemOwnershipRepository.count()).isZero();
            softly.assertThat(bomiRepository.findById(wearer.getId()).orElseThrow().getLook().getTopItemId())
                    .isEqualTo(defaultTop.getId());
        });
    }

    @Test
    void PROD에서_삭제하면_이미지_URL을_담은_삭제_이벤트를_발행한다() {
        // given
        BomiItem medal = saveItem("메달", BomiSlot.NECK, false, false);
        String imageUrl = saveImage(medal, "items/neck-22222222-2222-2222-2222-222222222222.avif");
        DataSourceContextHolder.setContext(DataSourceContextHolder.PROD);

        // when
        bomiItemAdminService.deleteItem(medal.getId());

        // then
        assertThat(applicationEvents.stream(BomiItemDeletedEvent.class))
                .containsExactly(new BomiItemDeletedEvent(medal.getId(), List.of(imageUrl)));
    }

    @Test
    void DEV에서_삭제하면_S3_삭제_이벤트를_발행하지_않는다() {
        // given
        BomiItem medal = saveItem("메달", BomiSlot.NECK, false, false);
        saveImage(medal, "items/neck-33333333-3333-3333-3333-333333333333.avif");
        DataSourceContextHolder.setContext(DataSourceContextHolder.DEV);

        // when
        bomiItemAdminService.deleteItem(medal.getId());

        // then
        assertSoftly(softly -> {
            softly.assertThat(bomiItemRepository.findById(medal.getId())).isEmpty();
            softly.assertThat(applicationEvents.stream(BomiItemDeletedEvent.class)).isEmpty();
        });
    }

    @Test
    void 기본_아이템과_맨몸은_삭제할_수_없다() {
        // given
        BomiItem defaultTop = saveItem("기본 스웨터", BomiSlot.TOP, true, true);
        BomiItem body = saveItem("맨몸", BomiSlot.BODY, true, false);

        // when & then
        assertSoftly(softly -> {
            softly.assertThatThrownBy(() -> bomiItemAdminService.deleteItem(defaultTop.getId()))
                    .isInstanceOf(CIllegalArgumentException.class);
            softly.assertThatThrownBy(() -> bomiItemAdminService.deleteItem(body.getId()))
                    .isInstanceOf(CIllegalArgumentException.class);
            softly.assertThat(bomiItemRepository.count()).isEqualTo(2);
        });
    }

    @Test
    void 기본_아이템을_특별로_바꾸면_보유_기록_없이_입은_회원만_갈아입힌다() {
        // given
        BomiItem defaultTop = saveItem("기본 스웨터", BomiSlot.TOP, true, true);
        BomiItem hoodie = saveItem("후드", BomiSlot.TOP, true, false);
        Bomi wearer = saveBomi("후드", look(hoodie.getId(), null, null));
        Bomi owner = saveBomi("예전보유", look(hoodie.getId(), null, null));
        own(owner.getMemberId(), hoodie);

        // when
        BomiItemBasicResponse response = bomiItemAdminService.changeBasic(
                hoodie.getId(),
                new ChangeBomiItemBasicRequest(false)
        );

        // then
        assertSoftly(softly -> {
            softly.assertThat(response.isBasic()).isFalse();
            softly.assertThat(response.redressedCount()).isEqualTo(1);
            softly.assertThat(bomiItemRepository.findById(hoodie.getId()).orElseThrow().isBasic()).isFalse();
            softly.assertThat(bomiRepository.findById(wearer.getId()).orElseThrow().getLook().getTopItemId())
                    .isEqualTo(defaultTop.getId());
            softly.assertThat(bomiRepository.findById(owner.getId()).orElseThrow().getLook().getTopItemId())
                    .isEqualTo(hoodie.getId());
        });
    }

    @Test
    void 특별_아이템을_기본으로_바꾸면_보유_기록은_남기고_갈아입히지_않는다() {
        // given
        BomiItem medal = saveItem("메달", BomiSlot.NECK, false, false);
        Bomi owner = saveBomi("보유", look(5L, medal.getId(), null));
        own(owner.getMemberId(), medal);

        // when
        BomiItemBasicResponse response = bomiItemAdminService.changeBasic(
                medal.getId(),
                new ChangeBomiItemBasicRequest(true)
        );

        // then
        assertSoftly(softly -> {
            softly.assertThat(response.isBasic()).isTrue();
            softly.assertThat(response.redressedCount()).isZero();
            softly.assertThat(bomiItemRepository.findById(medal.getId()).orElseThrow().isBasic()).isTrue();
            softly.assertThat(bomiItemOwnershipRepository.count()).isEqualTo(1);
            softly.assertThat(bomiRepository.findById(owner.getId()).orElseThrow().getLook().getNeckItemId())
                    .isEqualTo(medal.getId());
        });
    }

    @Test
    void 해금_조건이_붙은_특별_아이템을_기본으로_바꾸면_조건을_지운다() {
        // given
        BomiItem medal = saveItem("메달", BomiSlot.NECK, false, false);
        saveCondition(medal, BomiUnlockType.STREAK_DAYS, 30);

        // when
        bomiItemAdminService.changeBasic(medal.getId(), new ChangeBomiItemBasicRequest(true));

        // then
        assertThat(bomiItemUnlockConditionRepository.findByItemId(medal.getId())).isEmpty();
    }

    @Test
    void 해금_조건을_저장하면_이미_달성한_회원에게_지급하고_새로_지급한_수를_준다() {
        // given
        BomiItem cape = saveItem("망토", BomiSlot.BACK, false, false);
        Member achieved = saveMemberWithMaxStreak("달성", 30);
        saveMemberWithMaxStreak("미달", 29);

        // when
        SaveBomiUnlockConditionResponse response = bomiItemAdminService.saveUnlockCondition(
                cape.getId(),
                new SaveBomiUnlockConditionRequest(BomiUnlockType.STREAK_DAYS, 30)
        );

        // then
        assertSoftly(softly -> {
            softly.assertThat(response.grantedCount()).isEqualTo(1);
            softly.assertThat(bomiItemOwnershipRepository.findAll())
                    .extracting(BomiItemOwnership::getMemberId)
                    .containsExactly(achieved.getId());
        });
    }

    @Test
    void 해금_조건을_다시_저장하면_종류와_기준을_바꾸고_소급을_다시_실행한다() {
        // given
        BomiItem cape = saveItem("망토", BomiSlot.BACK, false, false);
        saveCondition(cape, BomiUnlockType.SECRET, 1);
        saveMemberWithMaxStreak("달성", 10);

        // when
        SaveBomiUnlockConditionResponse response = bomiItemAdminService.saveUnlockCondition(
                cape.getId(),
                new SaveBomiUnlockConditionRequest(BomiUnlockType.STREAK_DAYS, 10)
        );

        // then
        assertSoftly(softly -> {
            softly.assertThat(response.grantedCount()).isEqualTo(1);
            softly.assertThat(bomiItemUnlockConditionRepository.findAll())
                    .extracting(BomiItemUnlockCondition::getType, BomiItemUnlockCondition::getThreshold)
                    .containsExactly(tuple(BomiUnlockType.STREAK_DAYS, 10));
        });
    }

    @Test
    void 비공개_아이템에_해금_조건을_저장하면_조건만_저장하고_지급하지_않는다() {
        // given
        BomiItem hidden = bomiItemRepository.save(BomiItem.builder()
                .name("비공개 망토")
                .slot(BomiSlot.BACK)
                .isBasic(false)
                .isDefault(false)
                .isVisible(false)
                .displayOrder(1)
                .build());
        saveMemberWithMaxStreak("달성", 30);

        // when
        SaveBomiUnlockConditionResponse response = bomiItemAdminService.saveUnlockCondition(
                hidden.getId(),
                new SaveBomiUnlockConditionRequest(BomiUnlockType.STREAK_DAYS, 30)
        );

        // then
        assertSoftly(softly -> {
            softly.assertThat(response.grantedCount()).isZero();
            softly.assertThat(bomiItemUnlockConditionRepository.findByItemId(hidden.getId())).isPresent();
            softly.assertThat(bomiItemOwnershipRepository.findAll()).isEmpty();
        });
    }

    @Test
    void 비공개_조건은_기준값을_0으로_저장한다() {
        // given
        BomiItem cape = saveItem("망토", BomiSlot.BACK, false, false);

        // when
        bomiItemAdminService.saveUnlockCondition(cape.getId(), new SaveBomiUnlockConditionRequest(BomiUnlockType.SECRET, 5));

        // then
        assertThat(bomiItemUnlockConditionRepository.findByItemId(cape.getId()))
                .get()
                .extracting(BomiItemUnlockCondition::getThreshold)
                .isEqualTo(0);
    }

    @Test
    void 비공개가_아닌_조건의_기준값이_0이면_예외가_발생한다() {
        // given
        BomiItem cape = saveItem("망토", BomiSlot.BACK, false, false);

        // when & then
        assertSoftly(softly -> {
            softly.assertThatThrownBy(() -> bomiItemAdminService.saveUnlockCondition(
                            cape.getId(),
                            new SaveBomiUnlockConditionRequest(BomiUnlockType.STREAK_DAYS, 0)
                    ))
                    .isInstanceOf(CIllegalArgumentException.class);
            softly.assertThat(bomiItemUnlockConditionRepository.findAll()).isEmpty();
        });
    }

    @Test
    void 기본_아이템과_맨몸에는_해금_조건을_둘_수_없다() {
        // given
        BomiItem basic = saveItem("기본 모자", BomiSlot.HEAD, true, false);
        BomiItem body = saveItem("맨몸", BomiSlot.BODY, false, false);
        SaveBomiUnlockConditionRequest request = new SaveBomiUnlockConditionRequest(BomiUnlockType.STREAK_DAYS, 1);

        // when & then
        assertSoftly(softly -> {
            softly.assertThatThrownBy(() -> bomiItemAdminService.saveUnlockCondition(basic.getId(), request))
                    .isInstanceOf(CIllegalArgumentException.class);
            softly.assertThatThrownBy(() -> bomiItemAdminService.saveUnlockCondition(body.getId(), request))
                    .isInstanceOf(CIllegalArgumentException.class);
            softly.assertThatThrownBy(() -> bomiItemAdminService.saveUnlockCondition(999L, request))
                    .isInstanceOf(CIllegalArgumentException.class);
            softly.assertThat(bomiItemUnlockConditionRepository.findAll()).isEmpty();
        });
    }

    @Test
    void 해금_조건을_지워도_이미_받은_회원의_보유와_해금_기록은_남는다() {
        // given
        BomiItem cape = saveItem("망토", BomiSlot.BACK, false, false);
        saveMemberWithMaxStreak("달성", 30);
        bomiItemAdminService.saveUnlockCondition(
                cape.getId(),
                new SaveBomiUnlockConditionRequest(BomiUnlockType.STREAK_DAYS, 30)
        );

        // when
        bomiItemAdminService.deleteUnlockCondition(cape.getId());

        // then
        assertSoftly(softly -> {
            softly.assertThat(bomiItemUnlockConditionRepository.findByItemId(cape.getId())).isEmpty();
            softly.assertThat(bomiItemUnlockRepository.findAll()).hasSize(1);
            softly.assertThat(bomiItemOwnershipRepository.findAll()).hasSize(1);
        });
    }

    @Test
    void 아이템을_삭제하면_해금_조건과_해금_기록도_지운다() {
        // given
        BomiItem cape = saveItem("망토", BomiSlot.BACK, false, false);
        saveMemberWithMaxStreak("달성", 30);
        bomiItemAdminService.saveUnlockCondition(
                cape.getId(),
                new SaveBomiUnlockConditionRequest(BomiUnlockType.STREAK_DAYS, 30)
        );

        // when
        bomiItemAdminService.deleteItem(cape.getId());

        // then
        assertSoftly(softly -> {
            softly.assertThat(bomiItemUnlockConditionRepository.findAll()).isEmpty();
            softly.assertThat(bomiItemUnlockRepository.findAll()).isEmpty();
        });
    }

    @Test
    void 꾸민_적_없는_회원에게_보여_주는_기본_아이템은_특별로_바꿀_수_없다() {
        // given
        BomiItem defaultTop = saveItem("기본 스웨터", BomiSlot.TOP, true, true);

        // when & then
        assertSoftly(softly -> {
            softly.assertThatThrownBy(() -> bomiItemAdminService.changeBasic(
                            defaultTop.getId(),
                            new ChangeBomiItemBasicRequest(false)
                    ))
                    .isInstanceOf(CIllegalArgumentException.class);
            softly.assertThat(bomiItemRepository.findById(defaultTop.getId()).orElseThrow().isBasic()).isTrue();
        });
    }

    @Test
    void 다른_아이템이_같은_이미지를_쓰면_삭제_이벤트에서_뺀다() {
        // given
        BomiItem medal = saveItem("메달", BomiSlot.NECK, false, false);
        BomiItem copy = saveItem("메달 복사본", BomiSlot.NECK, false, false);
        String sharedUrl = saveImage(medal, "items/neck-44444444-4444-4444-4444-444444444444.avif");
        String ownUrl = saveImage(medal, "items/neck-55555555-5555-5555-5555-555555555555.avif", 41);
        saveImage(copy, "items/neck-44444444-4444-4444-4444-444444444444.avif");
        DataSourceContextHolder.setContext(DataSourceContextHolder.PROD);

        // when
        bomiItemAdminService.deleteItem(medal.getId());

        // then
        assertThat(applicationEvents.stream(BomiItemDeletedEvent.class))
                .containsExactly(new BomiItemDeletedEvent(medal.getId(), List.of(ownUrl)));
        assertThat(bomiItemImageRepository.findAllByItemId(copy.getId()))
                .extracting(BomiItemImage::getImageUrl)
                .containsExactly(sharedUrl);
    }

    @Test
    void 선택_슬롯_아이템을_삭제하면_입은_회원의_그_슬롯을_비운다() {
        // given
        BomiItem medal = saveItem("메달", BomiSlot.NECK, false, false);
        Bomi wearer = saveBomi("메달", look(5L, medal.getId(), null));

        // when
        BomiItemDeleteResponse response = bomiItemAdminService.deleteItem(medal.getId());

        // then
        assertSoftly(softly -> {
            softly.assertThat(response.redressedCount()).isEqualTo(1);
            softly.assertThat(bomiRepository.findById(wearer.getId()).orElseThrow().getLook().getNeckItemId()).isNull();
        });
    }

    @Test
    void 없는_아이템을_삭제하거나_기본_특별_여부를_바꾸면_예외가_발생한다() {
        // when & then
        assertSoftly(softly -> {
            softly.assertThatThrownBy(() -> bomiItemAdminService.deleteItem(999_999L))
                    .isInstanceOf(CIllegalArgumentException.class)
                    .extracting("errorDetail")
                    .isEqualTo(ErrorDetail.ENTITY_NOT_FOUND);
            softly.assertThatThrownBy(() -> bomiItemAdminService.changeBasic(
                            999_999L,
                            new ChangeBomiItemBasicRequest(false)
                    ))
                    .isInstanceOf(CIllegalArgumentException.class)
                    .extracting("errorDetail")
                    .isEqualTo(ErrorDetail.ENTITY_NOT_FOUND);
        });
    }

    @Test
    void 맨몸은_기본_특별_여부를_바꿀_수_없다() {
        // given
        BomiItem body = saveItem("맨몸", BomiSlot.BODY, true, false);

        // when & then
        assertThatThrownBy(() -> bomiItemAdminService.changeBasic(body.getId(), new ChangeBomiItemBasicRequest(false)))
                .isInstanceOf(CIllegalArgumentException.class);
    }

    @Test
    void 특별로_바꿀_때_다른_아이템만_보유한_착용자는_갈아입힌다() {
        // given
        BomiItem defaultTop = saveItem("기본 스웨터", BomiSlot.TOP, true, true);
        BomiItem hoodie = saveItem("후드", BomiSlot.TOP, true, false);
        BomiItem medal = saveItem("메달", BomiSlot.NECK, false, false);
        Bomi wearer = saveBomi("후드", look(hoodie.getId(), null, null));
        own(wearer.getMemberId(), medal);

        // when
        bomiItemAdminService.changeBasic(hoodie.getId(), new ChangeBomiItemBasicRequest(false));

        // then
        assertThat(bomiRepository.findById(wearer.getId()).orElseThrow().getLook().getTopItemId())
                .isEqualTo(defaultTop.getId());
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
                .isVisible(true)
                .displayOrder(displayOrder)
                .build());
    }

    private BomiItem saveItem(String name, BomiSlot slot, boolean isBasic, boolean isDefault) {
        return bomiItemRepository.save(BomiItem.builder()
                .name(name)
                .slot(slot)
                .isBasic(isBasic)
                .isDefault(isDefault)
                .isVisible(true)
                .displayOrder(1)
                .build());
    }

    private void saveCondition(BomiItem item, BomiUnlockType type, int threshold) {
        bomiItemUnlockConditionRepository.save(BomiItemUnlockCondition.builder()
                .itemId(item.getId())
                .type(type)
                .threshold(threshold)
                .build());
    }

    private Member saveMemberWithMaxStreak(String nickname, int maxDayCount) {
        Member member = memberRepository.save(MemberFixture.createMember(nickname));
        bomiContinueReadingRepository.save(BomiContinueReading.builder()
                .memberId(member.getId())
                .maxDayCount(maxDayCount)
                .build());
        return member;
    }

    private Bomi saveBomi(String nickname, BomiLook look) {
        Member member = memberRepository.save(MemberFixture.createMember(nickname));
        return bomiRepository.save(Bomi.builder()
                .memberId(member.getId())
                .look(look)
                .build());
    }

    private BomiLook look(Long topItemId, Long neckItemId, Long headItemId) {
        return BomiLook.builder()
                .pose(BomiPose.STANDING)
                .hairItemId(1L)
                .faceItemId(3L)
                .topItemId(topItemId)
                .bottomItemId(6L)
                .shoesItemId(7L)
                .neckItemId(neckItemId)
                .headItemId(headItemId)
                .build();
    }

    private String saveImage(BomiItem item, String objectKey) {
        return saveImage(item, objectKey, 40);
    }

    private String saveImage(BomiItem item, String objectKey, int zIndex) {
        String imageUrl = S3_URL + objectKey;
        bomiItemImageRepository.save(BomiItemImage.builder()
                .itemId(item.getId())
                .pose(BomiPose.STANDING)
                .role(BomiImageRole.BASE)
                .imageUrl(imageUrl)
                .zIndex(zIndex)
                .build());
        return imageUrl;
    }

    private void own(Long memberId, BomiItem item) {
        bomiItemOwnershipRepository.save(BomiItemOwnership.builder()
                .memberId(memberId)
                .itemId(item.getId())
                .build());
    }

    private BomiItem saveHiddenItem(BomiSlot slot, int displayOrder) {
        return bomiItemRepository.save(BomiItem.builder()
                .name("비공개 아이템")
                .slot(slot)
                .isBasic(true)
                .isDefault(false)
                .isVisible(false)
                .displayOrder(displayOrder)
                .build());
    }

    private int displayOrderOf(BomiItem item) {
        return bomiItemRepository.findById(item.getId()).orElseThrow().getDisplayOrder();
    }
}
