package me.bombom.api.v1.bomi.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import me.bombom.api.v1.bomi.domain.BomiBadge;
import me.bombom.api.v1.bomi.domain.BomiContinueReading;
import me.bombom.api.v1.bomi.domain.BomiItem;
import me.bombom.api.v1.bomi.domain.BomiItemOwnership;
import me.bombom.api.v1.bomi.domain.BomiItemUnlock;
import me.bombom.api.v1.bomi.domain.BomiItemUnlockCondition;
import me.bombom.api.v1.bomi.domain.BomiSlot;
import me.bombom.api.v1.bomi.domain.BomiUnlockType;
import me.bombom.api.v1.bomi.repository.BomiBadgeRepository;
import me.bombom.api.v1.bomi.repository.BomiContinueReadingRepository;
import me.bombom.api.v1.bomi.repository.BomiItemOwnershipRepository;
import me.bombom.api.v1.bomi.repository.BomiItemRepository;
import me.bombom.api.v1.bomi.repository.BomiItemUnlockRepository;
import me.bombom.api.v1.bomi.service.unlock.BomiUnlockBackfill;
import me.bombom.api.v1.bomi.service.unlock.ChallengeCompleteUnlockBackfill;
import me.bombom.api.v1.bomi.service.unlock.ChallengeJoinUnlockBackfill;
import me.bombom.api.v1.bomi.service.unlock.SecretUnlockBackfill;
import me.bombom.api.v1.bomi.service.unlock.StreakDaysUnlockBackfill;
import me.bombom.api.v1.challenge.domain.Challenge;
import me.bombom.api.v1.challenge.domain.ChallengeParticipant;
import me.bombom.api.v1.challenge.repository.ChallengeParticipantRepository;
import me.bombom.api.v1.challenge.repository.ChallengeRepository;
import me.bombom.api.v1.common.config.QuerydslConfig;
import me.bombom.api.v1.common.config.TimeConfig;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.member.fixture.MemberFixture;
import me.bombom.api.v1.member.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/**
 * 소급 지급에 MySQL 문법(INSERT IGNORE)을 쓰므로 테스트 설정의 MySQL 모드 H2를 쓴다.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = Replace.NONE)
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:bomi_unlock_backfill;MODE=MySQL;DB_CLOSE_DELAY=-1")
@Import({
        BomiUnlockBackfillService.class,
        StreakDaysUnlockBackfill.class,
        ChallengeJoinUnlockBackfill.class,
        ChallengeCompleteUnlockBackfill.class,
        SecretUnlockBackfill.class,
        QuerydslConfig.class,
        TimeConfig.class
})
class BomiUnlockBackfillServiceTest {

    @Autowired
    private BomiUnlockBackfillService bomiUnlockBackfillService;

    @Autowired
    private List<BomiUnlockBackfill> backfills;

    @Autowired
    private BomiItemRepository bomiItemRepository;

    @Autowired
    private BomiItemUnlockRepository bomiItemUnlockRepository;

    @Autowired
    private BomiItemOwnershipRepository bomiItemOwnershipRepository;

    @Autowired
    private BomiContinueReadingRepository bomiContinueReadingRepository;

    @Autowired
    private BomiBadgeRepository bomiBadgeRepository;

    @Autowired
    private ChallengeRepository challengeRepository;

    @Autowired
    private ChallengeParticipantRepository challengeParticipantRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private Clock clock;

    @Test
    void 연속_읽기_최고_기록이_기준_이상인_회원에게_해금_기록과_보유를_만든다() {
        BomiItem item = saveItem(true);
        Member achieved = saveMemberWithMaxStreak("달성", 30);
        Member notAchieved = saveMemberWithMaxStreak("미달", 29);

        int grantedCount = bomiUnlockBackfillService.backfill(item, condition(item, BomiUnlockType.STREAK_DAYS, 30));

        assertSoftly(softly -> {
            softly.assertThat(grantedCount).isEqualTo(1);
            softly.assertThat(bomiItemUnlockRepository.findAll())
                    .extracting(BomiItemUnlock::getMemberId)
                    .containsExactly(achieved.getId());
            softly.assertThat(bomiItemOwnershipRepository.findAll())
                    .extracting(BomiItemOwnership::getMemberId)
                    .containsExactly(achieved.getId())
                    .doesNotContain(notAchieved.getId());
        });
    }

    @Test
    void 시작된_챌린지_참여_수가_기준_이상인_회원에게만_지급한다() {
        BomiItem item = saveItem(true);
        LocalDate today = LocalDate.now(clock);
        Challenge started = saveChallenge(today, 1);
        Challenge notStarted = saveChallenge(today.plusDays(1), 2);
        Member joinedStarted = saveMember("시작된참여");
        Member onlyNotStarted = saveMember("시작전");
        saveParticipant(started, joinedStarted);
        saveParticipant(notStarted, joinedStarted);
        saveParticipant(notStarted, onlyNotStarted);

        int grantedCount = bomiUnlockBackfillService.backfill(item, condition(item, BomiUnlockType.CHALLENGE_JOIN, 1));

        assertSoftly(softly -> {
            softly.assertThat(grantedCount).isEqualTo(1);
            softly.assertThat(bomiItemOwnershipRepository.findAll())
                    .extracting(BomiItemOwnership::getMemberId)
                    .containsExactly(joinedStarted.getId());
        });
    }

    @Test
    void 시작되지_않은_챌린지는_참여_수에_세지_않는다() {
        BomiItem item = saveItem(true);
        LocalDate today = LocalDate.now(clock);
        Member member = saveMember("참여");
        saveParticipant(saveChallenge(today, 1), member);
        saveParticipant(saveChallenge(today.plusDays(1), 2), member);

        int grantedCount = bomiUnlockBackfillService.backfill(item, condition(item, BomiUnlockType.CHALLENGE_JOIN, 2));

        assertThat(grantedCount).isZero();
    }

    @Test
    void 챌린지_배지_수가_기준_이상인_회원에게만_지급한다() {
        BomiItem item = saveItem(true);
        Member completedTwice = saveMember("두번수료");
        Member completedOnce = saveMember("한번수료");
        saveBadge(completedTwice, "CHALLENGE");
        saveBadge(completedTwice, "CHALLENGE");
        saveBadge(completedOnce, "CHALLENGE");
        saveBadge(completedOnce, "RANKING");

        int grantedCount = bomiUnlockBackfillService.backfill(item, condition(item, BomiUnlockType.CHALLENGE_COMPLETE, 2));

        assertSoftly(softly -> {
            softly.assertThat(grantedCount).isEqualTo(1);
            softly.assertThat(bomiItemOwnershipRepository.findAll())
                    .extracting(BomiItemOwnership::getMemberId)
                    .containsExactly(completedTwice.getId());
        });
    }

    @Test
    void 비공개_조건은_해금_기록이_남은_회원에게도_지급하지_않는다() {
        BomiItem item = saveItem(true);
        Member revoked = saveMemberWithMaxStreak("회수", 100);
        saveUnlock(revoked, item);

        int grantedCount = bomiUnlockBackfillService.backfill(item, condition(item, BomiUnlockType.SECRET, 0));

        assertSoftly(softly -> {
            softly.assertThat(grantedCount).isZero();
            softly.assertThat(bomiItemOwnershipRepository.findAll()).isEmpty();
        });
    }

    @Test
    void 회수된_회원은_바뀐_조건을_달성하지_않았으면_다시_지급하지_않는다() {
        BomiItem item = saveItem(true);
        Member revoked = saveMemberWithMaxStreak("회수", 3);
        saveUnlock(revoked, item);

        int grantedCount = bomiUnlockBackfillService.backfill(item, condition(item, BomiUnlockType.STREAK_DAYS, 100));

        assertSoftly(softly -> {
            softly.assertThat(grantedCount).isZero();
            softly.assertThat(bomiItemOwnershipRepository.findAll()).isEmpty();
        });
    }

    @Test
    void 탈퇴해_member_행이_없는_회원에게는_지급하지_않는다() {
        BomiItem item = saveItem(true);
        Member member = saveMemberWithMaxStreak("회원", 30);
        bomiContinueReadingRepository.save(BomiContinueReading.builder()
                .memberId(Long.MAX_VALUE)
                .maxDayCount(30)
                .build());

        int grantedCount = bomiUnlockBackfillService.backfill(item, condition(item, BomiUnlockType.STREAK_DAYS, 30));

        assertSoftly(softly -> {
            softly.assertThat(grantedCount).isEqualTo(1);
            softly.assertThat(bomiItemUnlockRepository.findAll())
                    .extracting(BomiItemUnlock::getMemberId)
                    .containsExactly(member.getId());
            softly.assertThat(bomiItemOwnershipRepository.findAll())
                    .extracting(BomiItemOwnership::getMemberId)
                    .containsExactly(member.getId());
        });
    }

    @Test
    void 다시_실행하면_이번에_새로_지급한_수만_돌려준다() {
        BomiItem item = saveItem(true);
        saveMemberWithMaxStreak("먼저", 30);
        BomiItemUnlockCondition condition = condition(item, BomiUnlockType.STREAK_DAYS, 30);
        bomiUnlockBackfillService.backfill(item, condition);
        saveMemberWithMaxStreak("나중", 30);

        int grantedCount = bomiUnlockBackfillService.backfill(item, condition);

        assertSoftly(softly -> {
            softly.assertThat(grantedCount).isEqualTo(1);
            softly.assertThat(bomiItemUnlockRepository.findAll()).hasSize(2);
            softly.assertThat(bomiItemOwnershipRepository.findAll()).hasSize(2);
        });
    }

    @Test
    void 이미_보유한_회원은_새로_지급한_수에_세지_않는다() {
        BomiItem item = saveItem(true);
        Member member = saveMemberWithMaxStreak("보유", 30);
        bomiItemOwnershipRepository.save(BomiItemOwnership.builder()
                .memberId(member.getId())
                .itemId(item.getId())
                .build());

        int grantedCount = bomiUnlockBackfillService.backfill(item, condition(item, BomiUnlockType.STREAK_DAYS, 30));

        assertSoftly(softly -> {
            softly.assertThat(grantedCount).isZero();
            softly.assertThat(bomiItemUnlockRepository.findAll()).hasSize(1);
            softly.assertThat(bomiItemOwnershipRepository.findAll()).hasSize(1);
        });
    }

    @Test
    void 비공개_아이템이면_지급하지_않는다() {
        BomiItem item = saveItem(false);
        saveMemberWithMaxStreak("회원", 30);

        int grantedCount = bomiUnlockBackfillService.backfill(item, condition(item, BomiUnlockType.STREAK_DAYS, 30));

        assertSoftly(softly -> {
            softly.assertThat(grantedCount).isZero();
            softly.assertThat(bomiItemUnlockRepository.findAll()).isEmpty();
        });
    }

    @Test
    void 모든_해금_조건_종류에_소급_지급이_있다() {
        assertThat(backfills)
                .extracting(BomiUnlockBackfill::type)
                .containsExactlyInAnyOrder(BomiUnlockType.values());
    }

    private BomiItem saveItem(boolean isVisible) {
        return bomiItemRepository.save(BomiItem.builder()
                .name("망토")
                .slot(BomiSlot.BACK)
                .isBasic(false)
                .isDefault(false)
                .isVisible(isVisible)
                .displayOrder(1)
                .build());
    }

    private BomiItemUnlockCondition condition(BomiItem item, BomiUnlockType type, int threshold) {
        return BomiItemUnlockCondition.builder()
                .itemId(item.getId())
                .type(type)
                .threshold(threshold)
                .build();
    }

    private void saveUnlock(Member member, BomiItem item) {
        bomiItemUnlockRepository.save(BomiItemUnlock.builder()
                .memberId(member.getId())
                .itemId(item.getId())
                .build());
    }

    private Member saveMember(String nickname) {
        return memberRepository.save(MemberFixture.createMember(nickname));
    }

    private Member saveMemberWithMaxStreak(String nickname, int maxDayCount) {
        Member member = saveMember(nickname);
        bomiContinueReadingRepository.save(BomiContinueReading.builder()
                .memberId(member.getId())
                .maxDayCount(maxDayCount)
                .build());
        return member;
    }

    private Challenge saveChallenge(LocalDate startDate, int generation) {
        return challengeRepository.save(Challenge.builder()
                .name("챌린지")
                .generation(generation)
                .startDate(startDate)
                .endDate(startDate.plusDays(14))
                .newsletterGroupId(1L)
                .build());
    }

    private void saveParticipant(Challenge challenge, Member member) {
        challengeParticipantRepository.save(ChallengeParticipant.builder()
                .challengeId(challenge.getId())
                .memberId(member.getId())
                .build());
    }

    private void saveBadge(Member member, String category) {
        bomiBadgeRepository.save(BomiBadge.builder()
                .memberId(member.getId())
                .badgeCategory(category)
                .badgeGrade("BRONZE")
                .build());
    }
}
