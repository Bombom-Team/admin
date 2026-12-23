package me.bombom.api.v1.inquiry.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import java.time.LocalDateTime;
import java.util.stream.IntStream;
import me.bombom.api.v1.article.domain.Article;
import me.bombom.api.v1.article.repository.ArticleRepository;
import me.bombom.api.v1.common.config.QuerydslConfig;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.inquiry.domain.InquiryCategory;
import me.bombom.api.v1.inquiry.domain.InquiryRoom;
import me.bombom.api.v1.inquiry.dto.response.HistoryArticleResponse;
import me.bombom.api.v1.inquiry.dto.response.HistoryInquiryResponse;
import me.bombom.api.v1.inquiry.dto.response.HistorySubscriptionResponse;
import me.bombom.api.v1.inquiry.dto.response.InquiryMemberHistoryResponse;
import me.bombom.api.v1.inquiry.fixture.InquiryCategoryFixture;
import me.bombom.api.v1.inquiry.fixture.InquiryRoomFixture;
import me.bombom.api.v1.inquiry.repository.InquiryCategoryRepository;
import me.bombom.api.v1.inquiry.repository.InquiryRoomRepository;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.member.fixture.MemberFixture;
import me.bombom.api.v1.member.repository.MemberRepository;
import me.bombom.api.v1.newsletter.domain.Newsletter;
import me.bombom.api.v1.newsletter.fixture.NewsletterFixture;
import me.bombom.api.v1.newsletter.repository.NewsletterRepository;
import me.bombom.api.v1.subscribe.domain.Subscribe;
import me.bombom.api.v1.subscribe.domain.SubscribeStatus;
import me.bombom.api.v1.subscribe.repository.SubscribeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@DataJpaTest
@Import({ InquiryMemberHistoryService.class, QuerydslConfig.class })
class InquiryMemberHistoryServiceTest {

    private static final LocalDateTime BASE_TIME = LocalDateTime.of(2026, 12, 1, 9, 0);

    @Autowired
    private InquiryMemberHistoryService inquiryMemberHistoryService;

    @Autowired
    private InquiryRoomRepository inquiryRoomRepository;

    @Autowired
    private InquiryCategoryRepository inquiryCategoryRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private SubscribeRepository subscribeRepository;

    @Autowired
    private ArticleRepository articleRepository;

    @Autowired
    private NewsletterRepository newsletterRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private InquiryCategory category;

    private long nextNewsletterDetailId = 1L;

    @BeforeEach
    void setUp() {
        category = inquiryCategoryRepository.save(InquiryCategoryFixture.createCategory("뉴스레터"));
    }

    @Test
    void 회원_방이면_가입_정보를_조회한다() {
        // given
        Member member = memberRepository.save(MemberFixture.createMember("봄봄"));
        InquiryRoom room = saveRoom(member.getId(), 0);

        // when
        InquiryMemberHistoryResponse response = inquiryMemberHistoryService.getMemberHistory(room.getId());

        // then
        assertThat(response.member().memberId()).isEqualTo(member.getId());
        assertThat(response.member().nickname()).isEqualTo("봄봄");
        assertThat(response.member().provider()).isEqualTo(member.getProvider());
        assertThat(response.member().createdAt()).isNotNull();
    }

    @Test
    void 구독_중인_뉴스레터만_구독_시작일_내림차순으로_뉴스레터_이름과_함께_조회한다() {
        // given
        Member member = memberRepository.save(MemberFixture.createMember("봄봄"));
        InquiryRoom room = saveRoom(member.getId(), 0);
        Newsletter older = saveNewsletter("뉴닉");
        Newsletter newer = saveNewsletter("어피티");
        Newsletter unsubscribing = saveNewsletter("해지중");
        saveSubscribe(member.getId(), older.getId(), SubscribeStatus.SUBSCRIBED, 1);
        saveSubscribe(member.getId(), newer.getId(), SubscribeStatus.SUBSCRIBED, 2);
        saveSubscribe(member.getId(), unsubscribing.getId(), SubscribeStatus.UNSUBSCRIBING, 3);

        // when
        InquiryMemberHistoryResponse response = inquiryMemberHistoryService.getMemberHistory(room.getId());

        // then
        assertThat(response.subscriptions())
                .extracting(HistorySubscriptionResponse::newsletterId, HistorySubscriptionResponse::newsletterName)
                .containsExactly(
                        tuple(newer.getId(), "어피티"),
                        tuple(older.getId(), "뉴닉"));
    }

    @Test
    void 최근_받은_아티클을_도착_시각_내림차순으로_10개만_조회한다() {
        // given
        Member member = memberRepository.save(MemberFixture.createMember("봄봄"));
        InquiryRoom room = saveRoom(member.getId(), 0);
        Newsletter newsletter = saveNewsletter("뉴닉");
        IntStream.rangeClosed(1, 11)
                .forEach(day -> saveArticle(member.getId(), newsletter.getId(), "아티클" + day, day));

        // when
        InquiryMemberHistoryResponse response = inquiryMemberHistoryService.getMemberHistory(room.getId());

        // then
        assertThat(response.recentArticles()).hasSize(10);
        assertThat(response.recentArticles())
                .extracting(HistoryArticleResponse::title)
                .startsWith("아티클11", "아티클10")
                .doesNotContain("아티클1");
        assertThat(response.recentArticles())
                .extracting(HistoryArticleResponse::newsletterName)
                .containsOnly("뉴닉");
    }

    @Test
    void 이전_문의는_현재_방을_빼고_생성일_내림차순으로_5개만_조회한다() {
        // given
        Member member = memberRepository.save(MemberFixture.createMember("봄봄"));
        IntStream.rangeClosed(1, 6).forEach(day -> saveRoom(member.getId(), day));
        InquiryRoom current = saveRoom(member.getId(), 7);

        // when
        InquiryMemberHistoryResponse response = inquiryMemberHistoryService.getMemberHistory(current.getId());

        // then
        assertThat(response.previousInquiries()).hasSize(5);
        assertThat(response.previousInquiries())
                .extracting(HistoryInquiryResponse::roomId)
                .doesNotContain(current.getId())
                .isSortedAccordingTo((a, b) -> Long.compare(b, a));
        assertThat(response.previousInquiries())
                .extracting(HistoryInquiryResponse::categoryName)
                .containsOnly("뉴스레터");
    }

    @Test
    void 카테고리가_없는_이전_문의는_카테고리_이름이_null이다() {
        // given
        Member member = memberRepository.save(MemberFixture.createMember("봄봄"));
        InquiryRoom uncategorized = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(member.getId(), null));
        InquiryRoom categorized = saveRoom(member.getId(), 1);
        InquiryRoom current = saveRoom(member.getId(), 2);

        // when
        InquiryMemberHistoryResponse response = inquiryMemberHistoryService.getMemberHistory(current.getId());

        // then
        assertThat(response.previousInquiries())
                .extracting(HistoryInquiryResponse::roomId, HistoryInquiryResponse::categoryName)
                .containsExactlyInAnyOrder(
                        tuple(uncategorized.getId(), null),
                        tuple(categorized.getId(), "뉴스레터"));
    }

    @Test
    void 이전_문의가_모두_카테고리가_없으면_카테고리를_조회하지_않고_이름은_null이다() {
        // given
        Member member = memberRepository.save(MemberFixture.createMember("봄봄"));
        inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(member.getId(), null));
        InquiryRoom current = saveRoom(member.getId(), 1);

        // when
        InquiryMemberHistoryResponse response = inquiryMemberHistoryService.getMemberHistory(current.getId());

        // then
        assertThat(response.previousInquiries())
                .extracting(HistoryInquiryResponse::categoryName)
                .containsExactly((String) null);
    }

    @Test
    void 비회원_방이면_회원_정보는_null이고_나머지는_빈_배열이다() {
        // given
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createGuestRoom("guest-1", category.getId()));

        // when
        InquiryMemberHistoryResponse response = inquiryMemberHistoryService.getMemberHistory(room.getId());

        // then
        assertThat(response).isEqualTo(InquiryMemberHistoryResponse.empty());
    }

    @Test
    void 회원_정보가_없으면_회원_정보는_null이고_나머지는_빈_배열이다() {
        // given
        InquiryRoom room = saveRoom(999_999L, 0);

        // when
        InquiryMemberHistoryResponse response = inquiryMemberHistoryService.getMemberHistory(room.getId());

        // then
        assertThat(response).isEqualTo(InquiryMemberHistoryResponse.empty());
    }

    @Test
    void 존재하지_않는_방이면_404_예외가_발생한다() {
        // when & then
        assertThatThrownBy(() -> inquiryMemberHistoryService.getMemberHistory(999_999L))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.ENTITY_NOT_FOUND);
    }

    private InquiryRoom saveRoom(Long memberId, int dayOffset) {
        InquiryRoom room = inquiryRoomRepository.save(InquiryRoomFixture.createMemberRoom(memberId, category.getId()));
        jdbcTemplate.update("UPDATE inquiry_room SET created_at = ? WHERE id = ?",
                BASE_TIME.plusDays(dayOffset), room.getId());
        return room;
    }

    private Newsletter saveNewsletter(String name) {
        return newsletterRepository.save(NewsletterFixture.createNewsletter(
                1L, nextNewsletterDetailId++, name, name + "@bombom.news"));
    }

    private void saveSubscribe(Long memberId, Long newsletterId, SubscribeStatus status, int dayOffset) {
        Subscribe subscribe = subscribeRepository.save(Subscribe.builder()
                .memberId(memberId)
                .newsletterId(newsletterId)
                .status(status)
                .build());
        jdbcTemplate.update("UPDATE subscribe SET created_at = ? WHERE id = ?",
                BASE_TIME.plusDays(dayOffset), subscribe.getId());
    }

    private void saveArticle(Long memberId, Long newsletterId, String title, int dayOffset) {
        articleRepository.save(Article.builder()
                .title(title)
                .contents("contents")
                .contentsSummary("summary")
                .contentsText("text")
                .memberId(memberId)
                .newsletterId(newsletterId)
                .arrivedDateTime(BASE_TIME.plusDays(dayOffset))
                .build());
    }
}
