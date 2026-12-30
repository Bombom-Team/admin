package me.bombom.api.v1.bomi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import me.bombom.api.v1.bomi.domain.Bomi;
import me.bombom.api.v1.bomi.domain.BomiBadge;
import me.bombom.api.v1.bomi.domain.BomiImageRole;
import me.bombom.api.v1.bomi.domain.BomiItem;
import me.bombom.api.v1.bomi.domain.BomiItemImage;
import me.bombom.api.v1.bomi.domain.BomiItemOwnership;
import me.bombom.api.v1.bomi.domain.BomiItemUnlockCondition;
import me.bombom.api.v1.bomi.domain.BomiUnlockType;
import me.bombom.api.v1.bomi.domain.BomiLook;
import me.bombom.api.v1.bomi.domain.BomiMemberSort;
import me.bombom.api.v1.bomi.domain.BomiMonthlyReading;
import me.bombom.api.v1.bomi.domain.BomiPose;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import me.bombom.api.v1.bomi.domain.BomiYearlyReading;
import me.bombom.api.v1.bomi.dto.request.BomiMembersRequest;
import me.bombom.api.v1.bomi.dto.request.GrantBomiItemRequest;
import me.bombom.api.v1.bomi.dto.response.GrantBomiItemResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemOwnerResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemResponse;
import me.bombom.api.v1.bomi.dto.response.BomiMemberMetricResponse;
import me.bombom.api.v1.bomi.repository.BomiBadgeRepository;
import me.bombom.api.v1.bomi.repository.BomiItemImageRepository;
import me.bombom.api.v1.bomi.repository.BomiItemOwnershipRepository;
import me.bombom.api.v1.bomi.repository.BomiItemRepository;
import me.bombom.api.v1.bomi.repository.BomiItemUnlockConditionRepository;
import me.bombom.api.v1.bomi.repository.BomiMonthlyReadingRepository;
import me.bombom.api.v1.bomi.repository.BomiRepository;
import me.bombom.api.v1.bomi.repository.BomiYearlyReadingRepository;
import me.bombom.api.v1.common.config.QuerydslConfig;
import me.bombom.api.v1.common.config.TimeConfig;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.CServerErrorException;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.member.fixture.MemberFixture;
import me.bombom.api.v1.member.repository.MemberRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/**
 * 부여에 MySQL 문법(ON DUPLICATE KEY UPDATE)을 쓰므로, 임베디드 DB로 바꾸지 않고 테스트 설정의 MySQL 모드 H2를 쓴다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = Replace.NONE)
@Import({BomiAdminService.class, BomiRedresser.class, QuerydslConfig.class, TimeConfig.class})
class BomiAdminServiceTest {

    @Autowired
    private BomiAdminService bomiAdminService;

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

    @Autowired
    private BomiItemUnlockConditionRepository bomiItemUnlockConditionRepository;

    @Autowired
    private BomiBadgeRepository bomiBadgeRepository;

    @Autowired
    private BomiYearlyReadingRepository bomiYearlyReadingRepository;

    @Autowired
    private BomiMonthlyReadingRepository bomiMonthlyReadingRepository;

    @Autowired
    private Clock clock;

    @Autowired
    private EntityManager entityManager;

    @Test
    void 아이템_목록_조회_시_STANDING_기본_이미지와_모든_레이어_이미지와_보유자_수를_준다() {
        // given
        BomiItem sweater = saveItem("기본 연두 스웨터", BomiSlot.TOP, true);
        BomiItem medal = saveItem("다독왕 메달", BomiSlot.NECK, false);
        saveImage(sweater, BomiPose.STANDING, BomiImageRole.BASE, "sweater-sleeve-standing", 40);
        saveImage(sweater, BomiPose.STANDING, BomiImageRole.BASE, "sweater", 30);
        saveImage(medal, BomiPose.STANDING, BomiImageRole.BLINK, "medal-blink", 71);
        saveImage(medal, BomiPose.STANDING, BomiImageRole.BASE, "medal", 70);
        own(saveMember("메달왕"), medal);
        own(saveMember("다독가"), medal);

        // when
        List<BomiItemResponse> items = bomiAdminService.getItems();

        // then
        assertSoftly(softly -> {
            softly.assertThat(items)
                    .extracting(BomiItemResponse::id)
                    .containsExactly(sweater.getId(), medal.getId());
            softly.assertThat(items.get(0).previewImageUrls()).containsExactly("sweater", "sweater-sleeve-standing");
            softly.assertThat(items.get(0).ownerCount()).isZero();
            softly.assertThat(items.get(0).isBasic()).isTrue();
            softly.assertThat(items.get(1).previewImageUrls()).containsExactly("medal");
            softly.assertThat(items.get(1).images())
                    .extracting(BomiItemResponse.Image::imageUrl, BomiItemResponse.Image::zIndex, BomiItemResponse.Image::role)
                    .containsExactly(
                            tuple("medal", 70, BomiImageRole.BASE),
                            tuple("medal-blink", 71, BomiImageRole.BLINK)
                    );
            softly.assertThat(items.get(0).images())
                    .extracting(BomiItemResponse.Image::zIndex)
                    .containsExactly(30, 40);
            softly.assertThat(items.get(1).ownerCount()).isEqualTo(2);
            softly.assertThat(items.get(1).slot()).isEqualTo(BomiSlot.NECK);
        });
    }

    @Test
    void 아이템_목록에_해금_조건을_붙이고_조건이_없으면_null을_준다() {
        // given
        BomiItem medal = saveItem("다독왕 메달", BomiSlot.NECK, false);
        BomiItem cape = saveItem("망토", BomiSlot.BACK, false);
        bomiItemUnlockConditionRepository.save(BomiItemUnlockCondition.builder()
                .itemId(cape.getId())
                .type(BomiUnlockType.CHALLENGE_COMPLETE)
                .threshold(1)
                .build());

        // when
        List<BomiItemResponse> items = bomiAdminService.getItems();

        // then
        assertThat(items)
                .extracting(BomiItemResponse::id, BomiItemResponse::unlockCondition)
                .containsExactly(
                        tuple(medal.getId(), null),
                        tuple(cape.getId(), new BomiItemResponse.UnlockCondition(BomiUnlockType.CHALLENGE_COMPLETE, 1))
                );
    }

    @Test
    void 아이템_목록은_슬롯_선언_순서_표시_순서_id_순이고_공개_여부와_표시_순서를_준다() {
        // given
        BomiItem medal = saveItem("다독왕 메달", BomiSlot.NECK, false, true, 1);
        BomiItem hoodie = saveItem("주황 후드", BomiSlot.TOP, true, false, 2);
        BomiItem sweater = saveItem("연두 스웨터", BomiSlot.TOP, true, true, 1);
        BomiItem knit = saveItem("반집업 니트", BomiSlot.TOP, true, true, 2);
        BomiItem hair = saveItem("단발", BomiSlot.HAIR, true, true, 1);

        // when
        List<BomiItemResponse> items = bomiAdminService.getItems();

        // then
        assertSoftly(softly -> {
            softly.assertThat(items)
                    .extracting(BomiItemResponse::id)
                    .containsExactly(hair.getId(), sweater.getId(), hoodie.getId(), knit.getId(), medal.getId());
            softly.assertThat(items.get(2).isVisible()).isFalse();
            softly.assertThat(items.get(2).displayOrder()).isEqualTo(2);
            softly.assertThat(items.get(1).isVisible()).isTrue();
            softly.assertThat(items.get(1).displayOrder()).isEqualTo(1);
        });
    }

    @Test
    void 보유자_목록은_부여일_최신순이고_착용_여부를_준다() {
        // given
        BomiItem medal = saveItem("다독왕 메달", BomiSlot.NECK, false);
        Member wearer = saveMember("착용회원");
        Member owner = saveMember("보유회원");
        own(wearer, medal);
        own(owner, medal);
        saveBomi(wearer, medal.getId());

        // when
        Page<BomiItemOwnerResponse> owners = bomiAdminService.getItemOwners(medal.getId(), PageRequest.of(0, 20));

        // then
        assertSoftly(softly -> {
            softly.assertThat(owners.getTotalElements()).isEqualTo(2);
            softly.assertThat(owners.getContent())
                    .extracting(BomiItemOwnerResponse::nickname)
                    .containsExactly("보유회원", "착용회원");
            softly.assertThat(owners.getContent())
                    .extracting(BomiItemOwnerResponse::isEquipped)
                    .containsExactly(false, true);
            softly.assertThat(owners.getContent().get(0).grantedAt()).isNotNull();
        });
    }

    @Test
    void 탈퇴한_회원의_보유_행은_보유자_목록과_보유자_수에서_빠진다() {
        // given
        BomiItem medal = saveItem("다독왕 메달", BomiSlot.NECK, false);
        own(saveMember("남은회원"), medal);
        bomiItemOwnershipRepository.save(BomiItemOwnership.builder()
                .memberId(999_999L)
                .itemId(medal.getId())
                .build());

        // when
        Page<BomiItemOwnerResponse> owners = bomiAdminService.getItemOwners(medal.getId(), PageRequest.of(0, 20));
        List<BomiItemResponse> items = bomiAdminService.getItems();

        // then
        assertSoftly(softly -> {
            softly.assertThat(owners.getTotalElements()).isEqualTo(1);
            softly.assertThat(items.get(0).ownerCount()).isEqualTo(1);
        });
    }

    @Test
    void 보유자_목록은_페이지_요청의_정렬을_무시한다() {
        // given
        BomiItem medal = saveItem("다독왕 메달", BomiSlot.NECK, false);
        own(saveMember("보유회원"), medal);

        // when
        Page<BomiItemOwnerResponse> owners = bomiAdminService.getItemOwners(
                medal.getId(),
                PageRequest.of(0, 20, Sort.by("unknownProperty"))
        );

        // then
        assertSoftly(softly -> softly.assertThat(owners.getTotalElements()).isEqualTo(1));
    }

    @Test
    void 없는_아이템의_보유자를_조회하면_예외가_발생한다() {
        // when & then
        assertThatThrownBy(() -> bomiAdminService.getItemOwners(999L, PageRequest.of(0, 20)))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.ENTITY_NOT_FOUND);
    }

    @Test
    void 여러_회원에게_부여하고_이미_가진_회원은_건너뛴다() {
        // given
        BomiItem medal = saveItem("다독왕 메달", BomiSlot.NECK, false);
        Member owner = saveMember("기존보유");
        Member first = saveMember("새회원1");
        Member second = saveMember("새회원2");
        own(owner, medal);
        GrantBomiItemRequest request = new GrantBomiItemRequest(
                List.of(owner.getId(), first.getId(), second.getId(), first.getId())
        );

        // when
        GrantBomiItemResponse response = bomiAdminService.grantItem(medal.getId(), request);

        // then
        assertSoftly(softly -> {
            softly.assertThat(response.grantedCount()).isEqualTo(2);
            softly.assertThat(response.skippedCount()).isEqualTo(1);
            softly.assertThat(bomiItemOwnershipRepository.findAll())
                    .extracting(BomiItemOwnership::getMemberId)
                    .containsExactlyInAnyOrder(owner.getId(), first.getId(), second.getId());
        });
    }

    @Test
    void 필수_슬롯의_특별_아이템도_부여한다() {
        // given
        BomiItem specialHair = saveItem("무지개 머리", BomiSlot.HAIR, false);
        Member member = saveMember("회원");
        GrantBomiItemRequest request = new GrantBomiItemRequest(List.of(member.getId()));

        // when
        GrantBomiItemResponse response = bomiAdminService.grantItem(specialHair.getId(), request);

        // then
        assertSoftly(softly -> {
            softly.assertThat(response.grantedCount()).isEqualTo(1);
            softly.assertThat(bomiItemOwnershipRepository.findAll())
                    .extracting(BomiItemOwnership::getMemberId)
                    .containsExactly(member.getId());
        });
    }

    @Test
    void 필수_슬롯의_특별_아이템을_회수하면_입고_있던_회원만_기본_아이템으로_갈아입힌다() {
        // given
        BomiItem defaultHair = saveItem("기본 단발", BomiSlot.HAIR, true);
        BomiItem specialHair = saveItem("무지개 머리", BomiSlot.HAIR, false);
        Member wearer = saveMember("착용회원");
        Member other = saveMember("다른회원");
        own(wearer, specialHair);
        own(other, specialHair);
        Bomi wearerBomi = saveBomiWithHair(wearer, specialHair.getId());
        Bomi otherBomi = saveBomiWithHair(other, specialHair.getId());

        // when
        bomiAdminService.revokeItem(specialHair.getId(), wearer.getId());

        // then
        assertSoftly(softly -> {
            softly.assertThat(bomiItemOwnershipRepository.findAll())
                    .extracting(BomiItemOwnership::getMemberId)
                    .containsExactly(other.getId());
            BomiLook wearerLook = bomiRepository.findById(wearerBomi.getId()).orElseThrow().getLook();
            softly.assertThat(wearerLook.getHairItemId()).isEqualTo(defaultHair.getId());
            softly.assertThat(wearerLook.getFaceItemId()).isEqualTo(3L);
            softly.assertThat(wearerLook.getTopItemId()).isEqualTo(5L);
            softly.assertThat(bomiRepository.findById(otherBomi.getId()).orElseThrow().getLook().getHairItemId())
                    .isEqualTo(specialHair.getId());
        });
    }

    @Test
    void 필수_슬롯의_특별_아이템을_입지_않은_회원에게서_회수하면_보유만_지운다() {
        // given
        saveItem("기본 단발", BomiSlot.HAIR, true);
        BomiItem longHair = saveItem("기본 장발", BomiSlot.HAIR, true, true, 2);
        BomiItem specialHair = saveItem("무지개 머리", BomiSlot.HAIR, false);
        Member member = saveMember("미착용회원");
        own(member, specialHair);
        Bomi bomi = saveBomiWithHair(member, longHair.getId());

        // when
        bomiAdminService.revokeItem(specialHair.getId(), member.getId());

        // then
        assertSoftly(softly -> {
            softly.assertThat(bomiItemOwnershipRepository.count()).isZero();
            softly.assertThat(bomiRepository.findById(bomi.getId()).orElseThrow().getLook().getHairItemId())
                    .isEqualTo(longHair.getId());
        });
    }

    @Test
    void 필수_슬롯에_공개된_기본_아이템이_없으면_착용_회원의_회수는_실패한다() {
        // given
        BomiItem specialHair = saveItem("무지개 머리", BomiSlot.HAIR, false);
        Member wearer = saveMember("착용회원");
        own(wearer, specialHair);
        saveBomiWithHair(wearer, specialHair.getId());

        // when & then
        assertThatThrownBy(() -> bomiAdminService.revokeItem(specialHair.getId(), wearer.getId()))
                .isInstanceOf(CServerErrorException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.INTERNAL_SERVER_ERROR);
    }

    @Test
    void 필수_슬롯에_공개된_기본_아이템이_없으면_미착용_회원의_회수도_실패한다() {
        // given
        BomiItem longHair = saveItem("기본 장발", BomiSlot.HAIR, true, true, 2);
        BomiItem specialHair = saveItem("무지개 머리", BomiSlot.HAIR, false);
        Member member = saveMember("미착용회원");
        own(member, specialHair);
        saveBomiWithHair(member, longHair.getId());

        // when & then
        assertThatThrownBy(() -> bomiAdminService.revokeItem(specialHair.getId(), member.getId()))
                .isInstanceOf(CServerErrorException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.INTERNAL_SERVER_ERROR);
    }

    @Test
    void 보유자_목록은_필수_슬롯_아이템의_착용_여부도_준다() {
        // given
        BomiItem specialHair = saveItem("무지개 머리", BomiSlot.HAIR, false);
        Member wearer = saveMember("착용회원");
        Member owner = saveMember("보유회원");
        own(wearer, specialHair);
        own(owner, specialHair);
        saveBomiWithHair(wearer, specialHair.getId());
        saveBomiWithHair(owner, 1L);

        // when
        Page<BomiItemOwnerResponse> owners = bomiAdminService.getItemOwners(specialHair.getId(), PageRequest.of(0, 20));

        // then
        assertSoftly(softly -> softly.assertThat(owners.getContent())
                .extracting(BomiItemOwnerResponse::nickname, BomiItemOwnerResponse::isEquipped)
                .containsExactly(tuple("보유회원", false), tuple("착용회원", true)));
    }

    @Test
    void 기본_아이템은_부여할_수_없다() {
        // given
        BomiItem sweater = saveItem("기본 연두 스웨터", BomiSlot.TOP, true);
        Member member = saveMember("회원");
        GrantBomiItemRequest request = new GrantBomiItemRequest(List.of(member.getId()));

        // when & then
        assertSoftly(softly -> {
            softly.assertThatThrownBy(() -> bomiAdminService.grantItem(sweater.getId(), request))
                    .isInstanceOf(CIllegalArgumentException.class)
                    .extracting("errorDetail")
                    .isEqualTo(ErrorDetail.INVALID_INPUT_VALUE);
            softly.assertThat(bomiItemOwnershipRepository.count()).isZero();
        });
    }

    @Test
    void 없는_회원이_섞이면_아무에게도_부여하지_않는다() {
        // given
        BomiItem medal = saveItem("다독왕 메달", BomiSlot.NECK, false);
        Member member = saveMember("회원");
        GrantBomiItemRequest request = new GrantBomiItemRequest(List.of(member.getId(), 999_999L));

        // when & then
        assertSoftly(softly -> {
            softly.assertThatThrownBy(() -> bomiAdminService.grantItem(medal.getId(), request))
                    .isInstanceOf(CIllegalArgumentException.class)
                    .extracting("errorDetail")
                    .isEqualTo(ErrorDetail.INVALID_INPUT_VALUE);
            softly.assertThat(bomiItemOwnershipRepository.count()).isZero();
        });
    }

    @Test
    void 회수하면_보유를_지우고_착용_중인_슬롯만_비운다() {
        // given
        BomiItem medal = saveItem("다독왕 메달", BomiSlot.NECK, false);
        BomiItem headband = saveItem("VIP 머리띠", BomiSlot.HEAD, false);
        Member member = saveMember("착용회원");
        own(member, medal);
        Bomi bomi = saveBomi(member, medal.getId(), headband.getId());

        // when
        bomiAdminService.revokeItem(medal.getId(), member.getId());

        // then
        BomiLook look = bomiRepository.findById(bomi.getId())
                .orElseThrow()
                .getLook();
        assertSoftly(softly -> {
            softly.assertThat(bomiItemOwnershipRepository.count()).isZero();
            softly.assertThat(look.getNeckItemId()).isNull();
            softly.assertThat(look.getHeadItemId()).isEqualTo(headband.getId());
            softly.assertThat(look.getHairItemId()).isEqualTo(1L);
        });
    }

    @Test
    void 보유하지_않은_회원을_회수해도_성공한다() {
        // given
        BomiItem medal = saveItem("다독왕 메달", BomiSlot.NECK, false);
        Member member = saveMember("미보유회원");

        // when
        bomiAdminService.revokeItem(medal.getId(), member.getId());

        // then
        assertSoftly(softly -> softly.assertThat(bomiItemOwnershipRepository.count()).isZero());
    }

    @Test
    void 기본_아이템은_회수할_수_없다() {
        // given
        BomiItem sweater = saveItem("기본 연두 스웨터", BomiSlot.TOP, true);
        Member member = saveMember("회원");

        // when & then
        assertThatThrownBy(() -> bomiAdminService.revokeItem(sweater.getId(), member.getId()))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.INVALID_INPUT_VALUE);
    }

    @Test
    void 메달_수_내림차순으로_정렬하고_같으면_회원_id_순이고_등급별_개수를_준다() {
        // given
        Member one = saveMember("메달1개");
        Member three = saveMember("메달3개");
        Member alsoOne = saveMember("또메달1개");
        saveMember("메달없음");
        saveRankingBadges(one, "GOLD");
        saveRankingBadges(three, "GOLD", "SILVER", "BRONZE");
        saveRankingBadges(alsoOne, "BRONZE");

        // when
        Page<BomiMemberMetricResponse> members = getMembers(BomiMemberSort.MEDAL_COUNT, null, null);

        // then
        assertSoftly(softly -> {
            softly.assertThat(members.getContent())
                    .extracting(BomiMemberMetricResponse::nickname)
                    .containsExactly("메달3개", "메달1개", "또메달1개", "메달없음");
            softly.assertThat(members.getContent().get(0).goldMedalCount()).isEqualTo(1);
            softly.assertThat(members.getContent().get(0).silverMedalCount()).isEqualTo(1);
            softly.assertThat(members.getContent().get(0).bronzeMedalCount()).isEqualTo(1);
            softly.assertThat(members.getContent().get(3).medalCount()).isZero();
        });
    }

    @Test
    void 최고_연속읽기_배지_내림차순으로_정렬하고_배지가_없으면_0이다() {
        // given
        Member week = saveMember("7일");
        Member hundred = saveMember("100일");
        Member none = saveMember("없음");
        saveStreakBadges(week, 7);
        saveStreakBadges(hundred, 7, 15, 30, 50, 100);

        // when
        Page<BomiMemberMetricResponse> members = getMembers(BomiMemberSort.BEST_STREAK, null, null);

        // then
        assertSoftly(softly -> {
            softly.assertThat(members.getContent())
                    .extracting(BomiMemberMetricResponse::nickname)
                    .containsExactly("100일", "7일", "없음");
            softly.assertThat(members.getContent())
                    .extracting(BomiMemberMetricResponse::bestStreakDays)
                    .containsExactly(100, 7, 0);
        });
    }

    @Test
    void 올해_읽은_수는_올해_연간_기록과_이번_달_기록을_더한다() {
        // given
        int thisYear = LocalDate.now(clock).getYear();
        Member reader = saveMember("다독가");
        Member lastYearReader = saveMember("작년독자");
        saveYearlyReading(reader, thisYear, 30);
        saveYearlyReading(lastYearReader, thisYear - 1, 500);
        saveMonthlyReading(reader, 5);

        // when
        Page<BomiMemberMetricResponse> members = getMembers(BomiMemberSort.YEARLY_READ_COUNT, null, null);

        // then
        assertSoftly(softly -> {
            softly.assertThat(members.getContent())
                    .extracting(BomiMemberMetricResponse::nickname)
                    .containsExactly("다독가", "작년독자");
            softly.assertThat(members.getContent())
                    .extracting(BomiMemberMetricResponse::yearlyReadCount)
                    .containsExactly(35L, 0L);
        });
    }

    @Test
    void 닉네임으로_검색한다() {
        // given
        saveMember("봄봄독자");
        saveMember("다른회원");

        // when
        Page<BomiMemberMetricResponse> members = getMembers(BomiMemberSort.MEDAL_COUNT, "봄봄", null);

        // then
        assertSoftly(softly -> {
            softly.assertThat(members.getTotalElements()).isEqualTo(1);
            softly.assertThat(members.getContent().get(0).nickname()).isEqualTo("봄봄독자");
        });
    }

    @Test
    void 아이템을_주면_보유_여부를_주고_없으면_비운다() {
        // given
        BomiItem medal = saveItem("다독왕 메달", BomiSlot.NECK, false);
        Member owner = saveMember("보유");
        saveMember("미보유");
        own(owner, medal);

        // when
        Page<BomiMemberMetricResponse> withItem = getMembers(BomiMemberSort.MEDAL_COUNT, null, medal.getId());
        Page<BomiMemberMetricResponse> withoutItem = getMembers(BomiMemberSort.MEDAL_COUNT, null, null);

        // then
        assertSoftly(softly -> {
            softly.assertThat(withItem.getContent())
                    .extracting(BomiMemberMetricResponse::owned)
                    .containsExactly(true, false);
            softly.assertThat(withoutItem.getContent())
                    .extracting(BomiMemberMetricResponse::owned)
                    .containsOnlyNulls();
        });
    }

    @Test
    void 가입일_오래된_순으로_정렬하고_가입일을_준다() {
        // given
        Member newer = saveMember("최근가입");
        Member older = saveMember("오래된가입");
        Member sameDay = saveMember("같은날가입");
        changeJoinedAt(newer, LocalDateTime.of(2026, 3, 1, 9, 0));
        changeJoinedAt(older, LocalDateTime.of(2025, 1, 1, 9, 0));
        changeJoinedAt(sameDay, LocalDateTime.of(2026, 3, 1, 9, 0));

        // when
        Page<BomiMemberMetricResponse> members = getMembers(BomiMemberSort.JOINED_AT, null, null);

        // then
        assertSoftly(softly -> {
            softly.assertThat(members.getContent())
                    .extracting(BomiMemberMetricResponse::nickname)
                    .containsExactly("오래된가입", "최근가입", "같은날가입");
            softly.assertThat(members.getContent().get(0).joinedAt()).isEqualTo(LocalDateTime.of(2025, 1, 1, 9, 0));
        });
    }

    @Test
    void 회원_목록의_페이지_크기는_100을_넘지_않는다() {
        // given
        saveMember("회원");

        // when
        Page<BomiMemberMetricResponse> members = bomiAdminService.getMembers(
                new BomiMembersRequest(BomiMemberSort.MEDAL_COUNT, null, null),
                PageRequest.of(0, 500)
        );

        // then
        assertSoftly(softly -> softly.assertThat(members.getSize()).isEqualTo(100));
    }

    @Test
    void 탈퇴한_회원의_배지는_회원_목록에_나오지_않는다() {
        // given
        Member member = saveMember("남은회원");
        saveRankingBadges(member, "GOLD");
        bomiBadgeRepository.save(BomiBadge.builder()
                .memberId(999_999L)
                .badgeCategory("RANKING")
                .badgeGrade("GOLD")
                .build());

        // when
        Page<BomiMemberMetricResponse> members = getMembers(BomiMemberSort.MEDAL_COUNT, null, null);

        // then
        assertSoftly(softly -> softly.assertThat(members.getContent())
                .extracting(BomiMemberMetricResponse::memberId)
                .containsExactly(member.getId()));
    }

    @Test
    void 페이지_요청에_정렬이_섞여_와도_지표_순서로_조회한다() {
        // given
        Member one = saveMember("메달1개");
        Member two = saveMember("메달2개");
        saveRankingBadges(one, "GOLD");
        saveRankingBadges(two, "GOLD", "SILVER");
        BomiMembersRequest request = new BomiMembersRequest(BomiMemberSort.MEDAL_COUNT, null, null);

        // when
        Page<BomiMemberMetricResponse> members = bomiAdminService.getMembers(
                request,
                PageRequest.of(0, 20, Sort.by("MEDAL_COUNT"))
        );

        // then
        assertSoftly(softly -> softly.assertThat(members.getContent())
                .extracting(BomiMemberMetricResponse::nickname)
                .containsExactly("메달2개", "메달1개"));
    }

    private void changeJoinedAt(Member member, LocalDateTime joinedAt) {
        entityManager.flush();
        entityManager.createNativeQuery("UPDATE member SET created_at = :joinedAt WHERE id = :id")
                .setParameter("joinedAt", joinedAt)
                .setParameter("id", member.getId())
                .executeUpdate();
        entityManager.clear();
    }

    private Page<BomiMemberMetricResponse> getMembers(BomiMemberSort sort, String name, Long itemId) {
        return bomiAdminService.getMembers(new BomiMembersRequest(sort, name, itemId), PageRequest.of(0, 20));
    }

    private void saveRankingBadges(Member member, String... grades) {
        for (String grade : grades) {
            bomiBadgeRepository.save(BomiBadge.builder()
                    .memberId(member.getId())
                    .badgeCategory("RANKING")
                    .badgeGrade(grade)
                    .build());
        }
    }

    private void saveStreakBadges(Member member, int... dayCounts) {
        for (int dayCount : dayCounts) {
            bomiBadgeRepository.save(BomiBadge.builder()
                    .memberId(member.getId())
                    .badgeCategory("STREAK")
                    .streakDayCount(dayCount)
                    .build());
        }
    }

    private void saveYearlyReading(Member member, int year, int count) {
        bomiYearlyReadingRepository.save(BomiYearlyReading.builder()
                .memberId(member.getId())
                .readingYear(year)
                .currentCount(count)
                .build());
    }

    private void saveMonthlyReading(Member member, int count) {
        bomiMonthlyReadingRepository.save(BomiMonthlyReading.builder()
                .memberId(member.getId())
                .currentCount(count)
                .build());
    }

    private BomiItem saveItem(String name, BomiSlot slot, boolean isBasic) {
        return bomiItemRepository.save(BomiItem.builder()
                .name(name)
                .slot(slot)
                .isBasic(isBasic)
                .isDefault(isBasic)
                .isVisible(true)
                .displayOrder(1)
                .build());
    }

    private BomiItem saveItem(
            String name,
            BomiSlot slot,
            boolean isBasic,
            boolean isVisible,
            int displayOrder
    ) {
        return bomiItemRepository.save(BomiItem.builder()
                .name(name)
                .slot(slot)
                .isBasic(isBasic)
                .isDefault(false)
                .isVisible(isVisible)
                .displayOrder(displayOrder)
                .build());
    }

    private void saveImage(
            BomiItem item,
            BomiPose pose,
            BomiImageRole role,
            String imageUrl,
            int zIndex
    ) {
        bomiItemImageRepository.save(BomiItemImage.builder()
                .itemId(item.getId())
                .pose(pose)
                .role(role)
                .imageUrl(imageUrl)
                .zIndex(zIndex)
                .build());
    }

    private Member saveMember(String nickname) {
        return memberRepository.save(MemberFixture.createMember(nickname));
    }

    private void own(Member member, BomiItem item) {
        bomiItemOwnershipRepository.save(BomiItemOwnership.builder()
                .memberId(member.getId())
                .itemId(item.getId())
                .build());
    }

    private Bomi saveBomiWithHair(Member member, Long hairItemId) {
        return bomiRepository.save(Bomi.builder()
                .memberId(member.getId())
                .look(BomiLook.builder()
                        .pose(BomiPose.STANDING)
                        .hairItemId(hairItemId)
                        .faceItemId(3L)
                        .topItemId(5L)
                        .bottomItemId(6L)
                        .shoesItemId(7L)
                        .build())
                .build());
    }

    private Bomi saveBomi(Member member, Long neckItemId) {
        return saveBomi(member, neckItemId, null);
    }

    private Bomi saveBomi(Member member, Long neckItemId, Long headItemId) {
        return bomiRepository.save(Bomi.builder()
                .memberId(member.getId())
                .look(BomiLook.builder()
                        .pose(BomiPose.STANDING)
                        .hairItemId(1L)
                        .faceItemId(3L)
                        .topItemId(5L)
                        .bottomItemId(6L)
                        .shoesItemId(7L)
                        .neckItemId(neckItemId)
                        .headItemId(headItemId)
                        .build())
                .build());
    }
}
