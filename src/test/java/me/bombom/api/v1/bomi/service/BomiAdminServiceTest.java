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
import me.bombom.api.v1.bomi.dto.response.BomiItemOwnerResponse;
import me.bombom.api.v1.bomi.dto.response.BomiItemResponse;
import me.bombom.api.v1.bomi.repository.BomiItemImageRepository;
import me.bombom.api.v1.bomi.repository.BomiItemOwnershipRepository;
import me.bombom.api.v1.bomi.repository.BomiItemRepository;
import me.bombom.api.v1.bomi.repository.BomiRepository;
import me.bombom.api.v1.common.config.QuerydslConfig;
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
@Import({BomiAdminService.class, QuerydslConfig.class})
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

    private void saveBomi(Member member, Long neckItemId) {
        bomiRepository.save(Bomi.builder()
                .memberId(member.getId())
                .look(BomiLook.builder()
                        .pose(BomiPose.STANDING)
                        .hairItemId(1L)
                        .faceItemId(3L)
                        .topItemId(5L)
                        .bottomItemId(6L)
                        .shoesItemId(7L)
                        .neckItemId(neckItemId)
                        .build())
                .build());
    }
}
