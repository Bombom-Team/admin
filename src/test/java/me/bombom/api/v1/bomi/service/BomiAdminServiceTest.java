package me.bombom.api.v1.bomi.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import java.util.List;
import me.bombom.api.v1.bomi.domain.Bomi;
import me.bombom.api.v1.bomi.domain.BomiImageRole;
import me.bombom.api.v1.bomi.domain.BomiItem;
import me.bombom.api.v1.bomi.domain.BomiItemImage;
import me.bombom.api.v1.bomi.domain.BomiItemOwnership;
import me.bombom.api.v1.bomi.domain.BomiLook;
import me.bombom.api.v1.bomi.domain.BomiPose;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import me.bombom.api.v1.bomi.dto.request.GrantBomiItemRequest;
import me.bombom.api.v1.bomi.dto.response.GrantBomiItemResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemOwnerResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemResponse;
import me.bombom.api.v1.bomi.repository.BomiItemImageRepository;
import me.bombom.api.v1.bomi.repository.BomiItemOwnershipRepository;
import me.bombom.api.v1.bomi.repository.BomiItemRepository;
import me.bombom.api.v1.bomi.repository.BomiRepository;
import me.bombom.api.v1.common.config.QuerydslConfig;
import me.bombom.api.v1.common.config.TimeConfig;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.member.fixture.MemberFixture;
import me.bombom.api.v1.member.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

@DataJpaTest
@Import({BomiAdminService.class, QuerydslConfig.class, TimeConfig.class})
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

    @Test
    void 아이템_목록_조회_시_STANDING_기본_이미지와_보유자_수를_준다() {
        // given
        BomiItem sweater = saveItem("기본 연두 스웨터", BomiSlot.TOP, true);
        BomiItem medal = saveItem("다독왕 메달", BomiSlot.NECK, false);
        saveImage(sweater, BomiPose.STANDING, BomiImageRole.BASE, "sweater-sleeve-standing", 40);
        saveImage(sweater, BomiPose.STANDING, BomiImageRole.BASE, "sweater", 30);
        saveImage(sweater, BomiPose.BOMBOM, BomiImageRole.BASE, "sweater-sleeve-bombom", 40);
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
            softly.assertThat(items.get(1).ownerCount()).isEqualTo(2);
            softly.assertThat(items.get(1).slot()).isEqualTo(BomiSlot.NECK);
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
        Member member = saveMember("착용회원");
        own(member, medal);
        Bomi bomi = saveBomi(member, medal.getId(), 8L);

        // when
        bomiAdminService.revokeItem(medal.getId(), member.getId());

        // then
        BomiLook look = bomiRepository.findById(bomi.getId())
                .orElseThrow()
                .getLook();
        assertSoftly(softly -> {
            softly.assertThat(bomiItemOwnershipRepository.count()).isZero();
            softly.assertThat(look.getNeckItemId()).isNull();
            softly.assertThat(look.getHeadItemId()).isEqualTo(8L);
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

    private BomiItem saveItem(String name, BomiSlot slot, boolean isBasic) {
        return bomiItemRepository.save(BomiItem.builder()
                .name(name)
                .slot(slot)
                .isBasic(isBasic)
                .isDefault(isBasic)
                .build());
    }

    private void saveImage(BomiItem item, BomiPose pose, BomiImageRole role, String imageUrl, int zIndex) {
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
