package me.bombom.api.v1.newsletter.service;

import me.bombom.api.v1.newsletter.dto.NewsletterTranslationItem;
import me.bombom.api.v1.newsletter.dto.NewsletterTranslationPatch;
import com.fasterxml.jackson.databind.ObjectMapper;
import me.bombom.api.v1.common.config.QuerydslConfig;
import me.bombom.api.v1.common.config.TimeConfig;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.newsletter.domain.Category;
import me.bombom.api.v1.newsletter.domain.Newsletter;
import me.bombom.api.v1.newsletter.domain.NewsletterDetail;
import me.bombom.api.v1.newsletter.domain.NewsletterPreviousStrategy;
import me.bombom.api.v1.newsletter.domain.NewsletterPublicationStatus;
import me.bombom.api.v1.newsletter.dto.CreateNewsletterRequest;
import me.bombom.api.v1.newsletter.dto.GetNewsletterResponse;
import me.bombom.api.v1.newsletter.dto.GetNewsletterSummaryResponse;
import me.bombom.api.v1.newsletter.dto.GetNewslettersRequest;
import me.bombom.api.v1.newsletter.dto.NewsletterSortType;
import me.bombom.api.v1.newsletter.dto.NewsletterStatusFilter;
import me.bombom.api.v1.newsletter.dto.UpdateNewsletterRequest;
import me.bombom.api.v1.newsletter.dto.UpdateNewsletterStatusRequest;
import me.bombom.api.v1.newsletter.fixture.NewsletterFixture;
import me.bombom.api.v1.newsletter.repository.CategoryRepository;
import me.bombom.api.v1.newsletter.repository.NewsletterDetailRepository;
import me.bombom.api.v1.newsletter.repository.NewsletterPreviousPolicyRepository;
import me.bombom.api.v1.newsletter.repository.NewsletterRepository;
import me.bombom.api.v1.newsletter.repository.NewsletterSubscriptionCountRepository;
import me.bombom.api.v1.subscribe.domain.NewsletterSubscriptionCount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.SoftAssertions.assertSoftly;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.time.LocalDate;
import java.util.List;

@DataJpaTest
@Import({ NewsletterService.class, QuerydslConfig.class, TimeConfig.class })
class NewsletterServiceTest {

    @Autowired
    private NewsletterService newsletterService;

    @Autowired
    private NewsletterRepository newsletterRepository;

    @Autowired
    private NewsletterDetailRepository newsletterDetailRepository;

    @Autowired
    private NewsletterPreviousPolicyRepository newsletterPreviousPolicyRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private NewsletterSubscriptionCountRepository newsletterSubscriptionCountRepository;

    @Test
    void 발행_국가를_변경하고_다른_필드만_수정해도_목록과_상세에서_유지한다() throws Exception {
        // given
        categoryRepository.save(NewsletterFixture.createCategory("테크"));
        ObjectMapper mapper = new ObjectMapper();
        CreateNewsletterRequest create = new CreateNewsletterRequest(
                "Weekly", "설명", "image", "weekly@example.com", "테크",
                "main", "subscribe", "weekly", "sender", null, null,
                NewsletterPreviousStrategy.INACTIVE, 0, 0, 0, null, null, "GB"
        );
        Long id = newsletterService.create(create);
        GetNewsletterResponse created = newsletterService.getNewsletterDetail(id);

        // when
        newsletterService.update(id, mapper.readValue("""
                {"publicationCountry":"US"}
                """, UpdateNewsletterRequest.class));
        newsletterService.update(id, mapper.readValue("""
                {"description":"새 설명"}
                """, UpdateNewsletterRequest.class));
        GetNewsletterResponse updated = newsletterService.getNewsletterDetail(id);
        List<GetNewsletterSummaryResponse> list = newsletterService.getNewsletters(
                new GetNewslettersRequest(null, null, null, null, null)
        );

        // then
        assertSoftly(softly -> {
            softly.assertThat(created.publicationCountry()).isEqualTo("GB");
            softly.assertThat(updated.publicationCountry()).isEqualTo("US");
            softly.assertThat(updated.description()).isEqualTo("새 설명");
            softly.assertThat(list)
                    .extracting(GetNewsletterSummaryResponse::publicationCountry)
                    .containsExactly("US");
        });
    }

    @Test
    @DisplayName("기존 발신 이메일과 대소문자만 다른 뉴스레터는 등록할 수 없다.")
    void rejectsDuplicateSenderEmailOnCreate() {
        categoryRepository.save(NewsletterFixture.createCategory("경제"));
        newsletterService.create(new CreateNewsletterRequest(
                "CFO", "설명", "image", "  editor@example.com ", "경제",
                "main", "subscribe", "weekly", "sender", null, null,
                NewsletterPreviousStrategy.INACTIVE, 0, 0, 0, null, null, null));
        assertThat(newsletterRepository.findAll().getFirst().getEmail()).isEqualTo("editor@example.com");
        CreateNewsletterRequest duplicate = new CreateNewsletterRequest(
                "CHO", "설명", "image", " EDITOR@example.com ", "경제",
                "main", "subscribe", "weekly", "sender", null, null,
                NewsletterPreviousStrategy.INACTIVE, 0, 0, 0, null, null, null);

        assertThatThrownBy(() -> newsletterService.create(duplicate))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.NEWSLETTER_SENDER_EMAIL_IN_USE);
        assertThat(newsletterRepository.count()).isOne();
        assertThat(newsletterDetailRepository.count()).isOne();
    }

    @Test
    void rejectsUpdateToAnotherNewslettersSenderEmail() throws Exception {
        categoryRepository.save(NewsletterFixture.createCategory("경제"));
        newsletterService.create(new CreateNewsletterRequest(
                "CFO", "설명", "image", "editor@example.com", "경제",
                "main", "subscribe", "weekly", "sender", null, null,
                NewsletterPreviousStrategy.INACTIVE, 0, 0, 0, null, null, null));
        Long id = newsletterService.create(new CreateNewsletterRequest(
                "CHO", "설명", "image", "cho@example.com", "경제",
                "main", "subscribe", "weekly", "sender", null, null,
                NewsletterPreviousStrategy.INACTIVE, 0, 0, 0, null, null, null));
        ObjectMapper mapper = new ObjectMapper();
        newsletterService.update(id, mapper.readValue(
                "{\"email\":\" CHO@example.com \"}", UpdateNewsletterRequest.class));
        UpdateNewsletterRequest duplicate = mapper.readValue(
                "{\"email\":\" EDITOR@example.com \"}", UpdateNewsletterRequest.class);

        assertThatThrownBy(() -> newsletterService.update(id, duplicate))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.NEWSLETTER_SENDER_EMAIL_IN_USE);
        assertThat(newsletterRepository.findById(id).orElseThrow().getEmail()).isEqualTo("CHO@example.com");
    }

    @ParameterizedTest
    @ValueSource(strings = {"VERIFY@example.com", "FIRST@example.com"})
    void rejectsVerificationEmailUsedByAnotherNewsletter(String email) throws Exception {
        categoryRepository.save(NewsletterFixture.createCategory("테크"));
        CreateNewsletterRequest first = new CreateNewsletterRequest(
                "첫 번째", "설명", "image", "first@example.com", "테크",
                "main", "subscribe", "weekly", "sender", null, null,
                NewsletterPreviousStrategy.INACTIVE, 0, 0, 0, null, List.of(" verify@example.com "), null);
        Long firstId = newsletterService.create(first);
        // 이전에 앞뒤 공백과 함께 저장된 발신 주소를 재현한다.
        newsletterRepository.findById(firstId).orElseThrow().update(null, null, null, " first@example.com ", null, null);
        CreateNewsletterRequest second = new CreateNewsletterRequest(
                "두 번째", "설명", "image", "second@example.com", "테크",
                "main", "subscribe", "weekly", "sender", null, null,
                NewsletterPreviousStrategy.INACTIVE, 0, 0, 0, null, null, null);
        Long id = newsletterService.create(second);
        UpdateNewsletterRequest request = new ObjectMapper().readValue(
                "{\"verificationEmails\":[\"%s\"]}".formatted(email), UpdateNewsletterRequest.class);

        assertThatThrownBy(() -> newsletterService.update(id, request))
                .isInstanceOf(CIllegalArgumentException.class)
                .extracting("errorDetail")
                .isEqualTo(ErrorDetail.NEWSLETTER_SENDER_EMAIL_IN_USE);
    }

    @Test
    @DisplayName("영어 번역을 함께 생성하고 PATCH에서 생략한 영어 설명을 유지한다.")
    void updateEnglishName() throws Exception {
        categoryRepository.save(NewsletterFixture.createCategory("테크"));
        newsletterService.create(new CreateNewsletterRequest(
                "이름", "설명", "image", "test@example.com", "테크",
                "main", "subscribe", "weekly", "sender", null, null,
                NewsletterPreviousStrategy.INACTIVE, 0, 0, 0, java.util.List.of(new NewsletterTranslationItem("en", "First", "Description"), new NewsletterTranslationItem("ja", "日本語", null)), List.of("Verify@example.com"), null
        ));
        Long id = newsletterRepository.findAll().getFirst().getId();

        newsletterService.update(id, new UpdateNewsletterRequest(
                null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null, java.util.List.of(new ObjectMapper().readValue("{\"language\":\"en\",\"name\":\"Updated\"}", NewsletterTranslationPatch.class)), null, null
        ));

        GetNewsletterResponse result = newsletterService.getNewsletterDetail(id);
        assertThat(result.verificationEmails()).containsExactly("verify@example.com");
        newsletterService.update(id, new ObjectMapper().readValue(
                "{\"verificationEmails\":[]}", UpdateNewsletterRequest.class));
        assertThat(newsletterService.getNewsletterDetail(id).verificationEmails()).isEmpty();
        assertSoftly(softly -> {
            softly.assertThat(result.name()).isEqualTo("이름");
            softly.assertThat(result.translations().getFirst().name()).isEqualTo("Updated");
            softly.assertThat(result.translations()).containsExactly(
                    new NewsletterTranslationItem("en", "Updated", "Description"),
                    new NewsletterTranslationItem("ja", "日本語", null));
        });
        newsletterService.update(id, new ObjectMapper().readValue(
                """
                {"translations":[{"language":"en","description":null}]}
                """, UpdateNewsletterRequest.class));
        assertThat(newsletterService.getNewsletterDetail(id).translations().getFirst().name()).isEqualTo("Updated");
        assertThat(newsletterService.getNewsletterDetail(id).translations().getFirst().description()).isNull();

        newsletterService.update(id, new ObjectMapper().readValue(
                """
                {"translations":[{"language":"en","name":null}]}
                """, UpdateNewsletterRequest.class));
        assertThat(newsletterService.getNewsletterDetail(id).translations()).extracting(NewsletterTranslationItem::language).containsExactly("ja");

    }

    @Test
    @DisplayName("뉴스레터를 생성한다.")
    void createNewsletter() {
        // given
        Category category = categoryRepository.save(NewsletterFixture.createCategory("경제"));

        CreateNewsletterRequest request = new CreateNewsletterRequest(
                "테스트 뉴스레터",
                "설명",
                "image.png",
                "test@test.com",
                "경제", // Category Name
                "main.com",
                "sub.com",
                "weekly",
                "sender",
                null,
                "email",
                NewsletterPreviousStrategy.INACTIVE,
                0,
                0,
                0, null, null, null
        );

        // when
        newsletterService.create(request);

        // then
        assertSoftly(softly -> {
            softly.assertThat(newsletterRepository.findAll()).hasSize(1);
            softly.assertThat(newsletterDetailRepository.findAll()).hasSize(1);
            softly.assertThat(newsletterPreviousPolicyRepository.findAll()).hasSize(1);

            Newsletter newsletter = newsletterRepository.findAll().getFirst();
            softly.assertThat(newsletter.getCategoryId()).isEqualTo(category.getId());
            softly.assertThat(newsletter.getPublicationCountry()).isEqualTo("KR");
        });
    }

    @Test
    @DisplayName("존재하지 않는 카테고리로 생성 시 예외가 발생한다.")
    void createNewsletter_invalidCategory() {
        // given
        CreateNewsletterRequest request = new CreateNewsletterRequest(
                "테스트 뉴스레터",
                "설명",
                "image.png",
                "test@test.com",
                "없는카테고리",
                "main.com",
                "sub.com",
                "weekly",
                "sender",
                null,
                "email",
                NewsletterPreviousStrategy.INACTIVE,
                0,
                0,
                0, null, null, null
        );

        // when & then
        assertThatThrownBy(() -> newsletterService.create(request))
                .isInstanceOf(CIllegalArgumentException.class)
                .hasMessage("존재하지 않는 데이터입니다.");
    }

    @Test
    @DisplayName("뉴스레터 목록을 조회한다.")
    void getNewslettersDetail() {
        // given
        Category category = categoryRepository.save(NewsletterFixture.createCategory("테크"));

        for (int i = 0; i < 30; i++) {
            NewsletterDetail detail = newsletterDetailRepository.save(NewsletterFixture.createDetail("weekly"));

            Newsletter newsletter = newsletterRepository.save(NewsletterFixture.createNewsletter(category.getId(), detail.getId(),
                            "Test Newsletter", "test@example.com"));

            newsletterSubscriptionCountRepository.save(NewsletterFixture.createSubscriptionCount(newsletter.getId(), 100));
        }

        GetNewslettersRequest request = new GetNewslettersRequest(null, null, null, null, null);

        // when
        List<GetNewsletterSummaryResponse> result = newsletterService.getNewsletters(request);

        // then
        assertSoftly(softly -> {
            softly.assertThat(result).hasSize(30);
            softly.assertThat(result.getFirst().name()).isEqualTo("Test Newsletter");
            softly.assertThat(result.getFirst().issueCycle()).isEqualTo("weekly");
        });
    }

    @Test
    @DisplayName("뉴스레터 목록을 인기순(구독자수)으로 정렬한다.")
    void getNewsletters_sortByPopularity() {
        // given
        Category category = categoryRepository.save(NewsletterFixture.createCategory("테크"));

        // Create 3 newsletters with different subscription counts
        createNewsletterWithSubscriberCount(category, "뉴스레터 1", 100);
        createNewsletterWithSubscriberCount(category, "뉴스레터 2", 300);
        createNewsletterWithSubscriberCount(category, "뉴스레터 3", 200);

        GetNewslettersRequest request = new GetNewslettersRequest(null, null, null, null, NewsletterSortType.POPULAR);

        // when
        List<GetNewsletterSummaryResponse> result = newsletterService.getNewsletters(request);

        // then
        assertSoftly(softly -> {
            softly.assertThat(result).hasSize(3);
            softly.assertThat(result.get(0).name()).isEqualTo("뉴스레터 2"); // 300
            softly.assertThat(result.get(1).name()).isEqualTo("뉴스레터 3"); // 200
            softly.assertThat(result.get(2).name()).isEqualTo("뉴스레터 1"); // 100
        });
    }

    @Test
    @DisplayName("뉴스레터 목록을 카테고리로 필터링한다.")
    void getNewsletters_filterByCategoryDetail() {
        // given
        Category tech = categoryRepository.save(NewsletterFixture.createCategory("테크"));
        Category economy = categoryRepository.save(NewsletterFixture.createCategory("경제"));

        createNewsletterWithCategory(tech, "테크 뉴스레터", "매주 월요일");
        createNewsletterWithCategory(economy, "경제 뉴스레터", "매주 화요일");

        GetNewslettersRequest request = new GetNewslettersRequest(null, "테크", null, null, null);

        // when
        List<GetNewsletterSummaryResponse> result = newsletterService.getNewsletters(request);

        // then
        assertSoftly(softly -> {
            softly.assertThat(result).hasSize(1);
            softly.assertThat(result.getFirst().categoryName()).isEqualTo("테크");
        });
    }

    @Test
    @DisplayName("뉴스레터 목록을 발행 주기로 검색한다.")
    void getNewsletters_searchByIssueCycleDetail() {
        // given
        Category tech = categoryRepository.save(NewsletterFixture.createCategory("테크"));

        createNewsletterWithCategory(tech, "월요 뉴스레터", "매주 월요일");
        createNewsletterWithCategory(tech, "화요 뉴스레터", "매주 화요일");

        GetNewslettersRequest request = new GetNewslettersRequest("월요일", null, null, null, null);

        // when
        List<GetNewsletterSummaryResponse> result = newsletterService.getNewsletters(request);

        // then
        assertSoftly(softly -> {
            softly.assertThat(result.getFirst().issueCycle()).isEqualTo("매주 월요일");
        });
    }

    @Test
    @DisplayName("뉴스레터 목록을 지난 뉴스레터 전략으로 필터링한다.")
    void getNewsletters_filterByPreviousStrategy() {
        // given
        Category category = categoryRepository.save(NewsletterFixture.createCategory("테크"));
        NewsletterDetail detail = newsletterDetailRepository.save(NewsletterFixture.createDetail("weekly"));

        // Newsletter 1: INACTIVE (default)
        Newsletter n1 = newsletterRepository.save(
                NewsletterFixture.createNewsletter(category.getId(), detail.getId(), "n1", "email1"));
        newsletterPreviousPolicyRepository.save(NewsletterFixture.createPreviousPolicy(n1.getId(),
                me.bombom.api.v1.newsletter.domain.NewsletterPreviousStrategy.INACTIVE));

        NewsletterDetail detail2 = newsletterDetailRepository.save(NewsletterFixture.createDetail("weekly"));

        // Newsletter 2: RECENT_ONLY
        Newsletter n2 = newsletterRepository.save(
                NewsletterFixture.createNewsletter(category.getId(), detail2.getId(), "n2", "email2"));
        newsletterPreviousPolicyRepository.save(NewsletterFixture.createPreviousPolicy(n2.getId(),
                me.bombom.api.v1.newsletter.domain.NewsletterPreviousStrategy.RECENT_ONLY));

        newsletterSubscriptionCountRepository.save(NewsletterSubscriptionCount.from(n1.getId()));
        newsletterSubscriptionCountRepository.save(NewsletterSubscriptionCount.from(n2.getId()));

        GetNewslettersRequest request = new GetNewslettersRequest(null, null,
                me.bombom.api.v1.newsletter.domain.NewsletterPreviousStrategy.RECENT_ONLY, null, null);

        // when
        List<GetNewsletterSummaryResponse> result = newsletterService.getNewsletters(request);

        // then
        assertSoftly(softly -> {
            softly.assertThat(result).hasSize(1);
            softly.assertThat(result.getFirst().name()).isEqualTo("n2");
            softly.assertThat(result.getFirst().previousStrategy()).isEqualTo("RECENT_ONLY");
        });
    }

    @Test
    @DisplayName("뉴스레터 상세 정보를 조회한다.")
    void getNewsletterDetail() {
        // given
        Category category = categoryRepository.save(NewsletterFixture.createCategory("테크"));
        NewsletterDetail detail = newsletterDetailRepository.save(NewsletterFixture.createDetail("weekly"));

        Newsletter newsletter = newsletterRepository
                .save(NewsletterFixture.createNewsletter(category.getId(), detail.getId(), "테크 뉴스레터",
                        "sender"));

        newsletterSubscriptionCountRepository
                .save(NewsletterFixture.createSubscriptionCount(newsletter.getId(), 100));

        // when
        GetNewsletterResponse response = newsletterService.getNewsletterDetail(newsletter.getId());

        // then
        assertSoftly(softly -> {
            softly.assertThat(response.name()).isEqualTo("테크 뉴스레터");
            softly.assertThat(response.categoryName()).isEqualTo("테크");
            softly.assertThat(response.sender()).isEqualTo("sender");
            softly.assertThat(response.subscriptionCount()).isEqualTo(100);
        });
    }

    @Test
    @DisplayName("존재하지 않는 뉴스레터 조회 시 예외가 발생한다.")
    void getNewsletter_Detail_notFound() {
        // when & then
        assertThatThrownBy(() -> newsletterService.getNewsletterDetail(999L))
                .isInstanceOf(CIllegalArgumentException.class);
    }

    @Test
    @DisplayName("뉴스레터 정보를 수정한다.")
    void updateNewsletter() {
        // given
        Category category = categoryRepository.save(NewsletterFixture.createCategory("테크"));
        Category newCategory = categoryRepository.save(NewsletterFixture.createCategory("경제"));

        NewsletterDetail detail = newsletterDetailRepository.save(NewsletterFixture.createDetail("weekly"));

        Newsletter newsletter = newsletterRepository
                .save(NewsletterFixture.createNewsletter(category.getId(), detail.getId(),
                        "Test Newsletter", "test@test.com"));
        newsletterPreviousPolicyRepository.save(NewsletterFixture.createPreviousPolicy(newsletter.getId(),
                me.bombom.api.v1.newsletter.domain.NewsletterPreviousStrategy.INACTIVE));

        UpdateNewsletterRequest request = new UpdateNewsletterRequest(
                "New Name",
                "New Desc",
                "new.img",
                "new@email.com",
                "경제",
                "new.com",
                "new-sub.com",
                "monthly",
                "new sender",
                "new-prev.com",
                false,
                "kakao",
                me.bombom.api.v1.newsletter.domain.NewsletterPreviousStrategy.FIXED_ONLY,
                10,
                null,
                null, null, null, null);

        // when
        newsletterService.update(newsletter.getId(), request);

        // then
        Newsletter updatedNewsletter = newsletterRepository.findById(newsletter.getId()).orElseThrow();
        NewsletterDetail updatedDetail = newsletterDetailRepository.findById(detail.getId()).orElseThrow();
        me.bombom.api.v1.newsletter.domain.NewsletterPreviousPolicy updatedPolicy = newsletterPreviousPolicyRepository
                .findByNewsletterId(newsletter.getId()).orElseThrow();

        assertSoftly(softly -> {
            softly.assertThat(updatedNewsletter.getName()).isEqualTo("New Name");
            softly.assertThat(updatedNewsletter.getDescription()).isEqualTo("New Desc");
            softly.assertThat(updatedNewsletter.getCategoryId()).isEqualTo(newCategory.getId());
            softly.assertThat(updatedDetail.getMainPageUrl()).isEqualTo("new.com");
            softly.assertThat(updatedDetail.getSubscribeMethod()).isEqualTo("kakao");
            softly.assertThat(updatedPolicy.getStrategy()).isEqualTo(
                    me.bombom.api.v1.newsletter.domain.NewsletterPreviousStrategy.FIXED_ONLY);
            softly.assertThat(updatedPolicy.getFixedCount()).isEqualTo(10);
        });
    }

    @Test
    @DisplayName("존재하지 않는 뉴스레터 수정 시 예외가 발생한다.")
    void updateNewsletter_notFound() {
        // given
        UpdateNewsletterRequest request = new UpdateNewsletterRequest(
                "New Name", null, null, null, null, null, null, null, null, null, null, null, null,
                null, null, null, null, null, null);

        // when & then
        assertThatThrownBy(() -> newsletterService.update(999L, request))
                .isInstanceOf(CIllegalArgumentException.class)
                .hasMessage("존재하지 않는 데이터입니다.");
    }

    @Test
    @DisplayName("뉴스레터를 삭제한다.")
    void deleteNewsletter() {
        // given
        Category category = categoryRepository.save(NewsletterFixture.createCategory("테크"));
        NewsletterDetail detail = newsletterDetailRepository.save(NewsletterFixture.createDetail("weekly"));

        Newsletter newsletter = newsletterRepository
                .save(NewsletterFixture.createNewsletter(category.getId(), detail.getId(),
                        "Test Newsletter", "test@test.com"));

        newsletterSubscriptionCountRepository.save(NewsletterSubscriptionCount.from(newsletter.getId()));

        // when
        newsletterService.delete(newsletter.getId());

        // then
        assertSoftly(softly -> {
            softly.assertThat(newsletterRepository.existsById(newsletter.getId())).isFalse();
            softly.assertThat(newsletterDetailRepository.existsById(detail.getId())).isFalse();
            softly.assertThat(newsletterSubscriptionCountRepository.findByNewsletterId(newsletter.getId()))
                    .isEmpty();
        });
    }

    @Test
    @DisplayName("발행 상태 ACTIVE 필터링")
    void getNewsletters_filterByStatusActive() {
        // given
        createNewsletterWithStatus(NewsletterPublicationStatus.ACTIVE, null);
        createNewsletterWithStatus(NewsletterPublicationStatus.SUSPENDED, LocalDate.now().minusMonths(3));
        createNewsletterWithStatus(NewsletterPublicationStatus.DISCONTINUED, LocalDate.now());

        GetNewslettersRequest request = new GetNewslettersRequest(null, null, null, NewsletterStatusFilter.ACTIVE, null);

        // when
        List<GetNewsletterSummaryResponse> result = newsletterService.getNewsletters(request);

        // then
        assertSoftly(softly -> {
            softly.assertThat(result).hasSize(1);
            softly.assertThat(result.getFirst().status()).isEqualTo("ACTIVE");
        });
    }

    @Test
    @DisplayName("발행 상태 SUSPENDED_VISIBLE 필터링 - suspendedAt 6개월 이내만 포함")
    void getNewsletters_filterByStatusSuspendedVisible() {
        // given
        createNewsletterWithStatus(NewsletterPublicationStatus.ACTIVE, null);
        createNewsletterWithStatus(NewsletterPublicationStatus.SUSPENDED, LocalDate.now().minusMonths(3));  // visible
        createNewsletterWithStatus(NewsletterPublicationStatus.SUSPENDED, LocalDate.now().minusMonths(9));  // hidden

        GetNewslettersRequest request = new GetNewslettersRequest(null, null, null, NewsletterStatusFilter.SUSPENDED_VISIBLE, null);

        // when
        List<GetNewsletterSummaryResponse> result = newsletterService.getNewsletters(request);

        // then
        assertSoftly(softly -> {
            softly.assertThat(result).hasSize(1);
            softly.assertThat(result.getFirst().status()).isEqualTo("SUSPENDED_VISIBLE");
        });
    }

    @Test
    @DisplayName("발행 상태 SUSPENDED_HIDDEN 필터링 - suspendedAt 6개월 초과만 포함")
    void getNewsletters_filterByStatusSuspendedHidden() {
        // given
        createNewsletterWithStatus(NewsletterPublicationStatus.ACTIVE, null);
        createNewsletterWithStatus(NewsletterPublicationStatus.SUSPENDED, LocalDate.now().minusMonths(3));  // visible
        createNewsletterWithStatus(NewsletterPublicationStatus.SUSPENDED, LocalDate.now().minusMonths(9));  // hidden

        GetNewslettersRequest request = new GetNewslettersRequest(null, null, null, NewsletterStatusFilter.SUSPENDED_HIDDEN, null);

        // when
        List<GetNewsletterSummaryResponse> result = newsletterService.getNewsletters(request);

        // then
        assertSoftly(softly -> {
            softly.assertThat(result).hasSize(1);
            softly.assertThat(result.getFirst().status()).isEqualTo("SUSPENDED_HIDDEN");
        });
    }

    @Test
    @DisplayName("발행 상태 DISCONTINUED 필터링")
    void getNewsletters_filterByStatusDiscontinued() {
        // given
        createNewsletterWithStatus(NewsletterPublicationStatus.ACTIVE, null);
        createNewsletterWithStatus(NewsletterPublicationStatus.DISCONTINUED, LocalDate.now());

        GetNewslettersRequest request = new GetNewslettersRequest(null, null, null, NewsletterStatusFilter.DISCONTINUED, null);

        // when
        List<GetNewsletterSummaryResponse> result = newsletterService.getNewsletters(request);

        // then
        assertSoftly(softly -> {
            softly.assertThat(result).hasSize(1);
            softly.assertThat(result.getFirst().status()).isEqualTo("DISCONTINUED");
        });
    }

    @Test
    @DisplayName("뉴스레터 상태를 SUSPENDED로 변경하면 status와 suspendedAt이 설정된다.")
    void updateStatus_toSuspended() {
        // given
        Newsletter newsletter = saveMinimalNewsletter();
        LocalDate suspendedAt = LocalDate.of(2025, 11, 1);
        UpdateNewsletterStatusRequest request = new UpdateNewsletterStatusRequest(
                NewsletterPublicationStatus.SUSPENDED, suspendedAt);

        // when
        newsletterService.updateStatus(newsletter.getId(), request);

        // then
        Newsletter updated = newsletterRepository.findById(newsletter.getId()).orElseThrow();
        assertSoftly(softly -> {
            softly.assertThat(updated.getStatus()).isEqualTo(NewsletterPublicationStatus.SUSPENDED);
            softly.assertThat(updated.getSuspendedAt()).isEqualTo(suspendedAt);
        });
    }

    @Test
    @DisplayName("SUSPENDED 변경 시 suspendedAt 미입력이면 오늘 날짜로 설정된다.")
    void updateStatus_toSuspended_nullSuspendedAtDefaultsToToday() {
        // given
        Newsletter newsletter = saveMinimalNewsletter();
        UpdateNewsletterStatusRequest request = new UpdateNewsletterStatusRequest(
                NewsletterPublicationStatus.SUSPENDED, null);

        // when
        newsletterService.updateStatus(newsletter.getId(), request);

        // then
        Newsletter updated = newsletterRepository.findById(newsletter.getId()).orElseThrow();
        assertThat(updated.getSuspendedAt()).isEqualTo(LocalDate.now());
    }

    @Test
    @DisplayName("뉴스레터 상태를 ACTIVE로 변경하면 suspendedAt이 null로 초기화된다.")
    void updateStatus_toActive_clearsSuspendedAt() {
        // given
        Newsletter newsletter = newsletterRepository.save(NewsletterFixture.createNewsletter(0L, 0L, "test", "email@test.com"));
        newsletter.updateStatus(NewsletterPublicationStatus.SUSPENDED, LocalDate.of(2025, 1, 1));
        newsletterRepository.save(newsletter);
        UpdateNewsletterStatusRequest request = new UpdateNewsletterStatusRequest(
                NewsletterPublicationStatus.ACTIVE, null);

        // when
        newsletterService.updateStatus(newsletter.getId(), request);

        // then
        Newsletter updated = newsletterRepository.findById(newsletter.getId()).orElseThrow();
        assertSoftly(softly -> {
            softly.assertThat(updated.getStatus()).isEqualTo(NewsletterPublicationStatus.ACTIVE);
            softly.assertThat(updated.getSuspendedAt()).isNull();
        });
    }

    @Test
    @DisplayName("뉴스레터 상태를 DISCONTINUED로 변경하면 suspendedAt이 설정된다.")
    void updateStatus_toDiscontinued() {
        // given
        Newsletter newsletter = saveMinimalNewsletter();
        LocalDate discontinuedAt = LocalDate.of(2025, 6, 1);
        UpdateNewsletterStatusRequest request = new UpdateNewsletterStatusRequest(
                NewsletterPublicationStatus.DISCONTINUED, discontinuedAt);

        // when
        newsletterService.updateStatus(newsletter.getId(), request);

        // then
        Newsletter updated = newsletterRepository.findById(newsletter.getId()).orElseThrow();
        assertSoftly(softly -> {
            softly.assertThat(updated.getStatus()).isEqualTo(NewsletterPublicationStatus.DISCONTINUED);
            softly.assertThat(updated.getSuspendedAt()).isEqualTo(discontinuedAt);
        });
    }

    @Test
    @DisplayName("존재하지 않는 뉴스레터 상태 변경 시 예외가 발생한다.")
    void updateStatus_notFound() {
        // given
        UpdateNewsletterStatusRequest request = new UpdateNewsletterStatusRequest(
                NewsletterPublicationStatus.ACTIVE, null);

        // when & then
        assertThatThrownBy(() -> newsletterService.updateStatus(999L, request))
                .isInstanceOf(CIllegalArgumentException.class)
                .hasMessage("존재하지 않는 데이터입니다.");
    }

    @Test
    @DisplayName("발행중 뉴스레터 조회 시 status는 ACTIVE이다.")
    void getNewsletterDetail_statusIsActive() {
        // given
        Newsletter newsletter = createNewsletterWithStatus(NewsletterPublicationStatus.ACTIVE, null);

        // when
        GetNewsletterResponse response = newsletterService.getNewsletterDetail(newsletter.getId());

        // then
        assertThat(response.status()).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("휴재 뉴스레터의 suspendedAt이 6개월 이내이면 status는 SUSPENDED_VISIBLE이다.")
    void getNewsletterDetail_statusIsSuspendedVisible() {
        // given
        LocalDate recentSuspendedAt = LocalDate.now().minusMonths(3);
        Newsletter newsletter = createNewsletterWithStatus(NewsletterPublicationStatus.SUSPENDED, recentSuspendedAt);

        // when
        GetNewsletterResponse response = newsletterService.getNewsletterDetail(newsletter.getId());

        // then
        assertSoftly(softly -> {
            softly.assertThat(response.status()).isEqualTo("SUSPENDED_VISIBLE");
            softly.assertThat(response.suspendedAt()).isEqualTo(recentSuspendedAt);
        });
    }

    @Test
    @DisplayName("휴재 뉴스레터의 suspendedAt이 6개월 초과이면 status는 SUSPENDED_HIDDEN이다.")
    void getNewsletterDetail_statusIsSuspendedHidden() {
        // given
        LocalDate oldSuspendedAt = LocalDate.now().minusMonths(9);
        Newsletter newsletter = createNewsletterWithStatus(NewsletterPublicationStatus.SUSPENDED, oldSuspendedAt);

        // when
        GetNewsletterResponse response = newsletterService.getNewsletterDetail(newsletter.getId());

        // then
        assertSoftly(softly -> {
            softly.assertThat(response.status()).isEqualTo("SUSPENDED_HIDDEN");
            softly.assertThat(response.suspendedAt()).isEqualTo(oldSuspendedAt);
        });
    }

    @Test
    @DisplayName("존재하지 않는 뉴스레터 삭제 시 예외가 발생한다.")
    void deleteNewsletter_notFound() {
        // when & then
        assertThatThrownBy(() -> newsletterService.delete(0L))
                .isInstanceOf(CIllegalArgumentException.class)
                .hasMessage("존재하지 않는 데이터입니다.");
    }

    private Newsletter saveMinimalNewsletter() {
        return newsletterRepository.save(NewsletterFixture.createNewsletter(0L, 0L, "test", "email@test.com"));
    }

    private Newsletter createNewsletterWithStatus(NewsletterPublicationStatus status, LocalDate suspendedAt) {
        Category category = categoryRepository.save(NewsletterFixture.createCategory("테크"));
        NewsletterDetail detail = newsletterDetailRepository.save(NewsletterFixture.createDetail("weekly"));
        Newsletter newsletter = newsletterRepository.save(NewsletterFixture.createNewsletter(category.getId(), detail.getId(), "test", "email@test.com"));
        newsletter.updateStatus(status, suspendedAt);
        return newsletterRepository.save(newsletter);
    }

    private void createNewsletterWithCategory(Category category, String name, String issueCycle) {
        NewsletterDetail detail = newsletterDetailRepository.save(NewsletterFixture.createDetail(issueCycle));
        Newsletter newsletter = newsletterRepository.save(NewsletterFixture.createNewsletter(category.getId(), detail.getId(), name, "email"));
        newsletterSubscriptionCountRepository.save(NewsletterSubscriptionCount.from(newsletter.getId()));
    }

    private void createNewsletterWithSubscriberCount(Category category, String name, int count) {
        NewsletterDetail detail = newsletterDetailRepository.save(NewsletterFixture.createDetail("weekly"));
        Newsletter newsletter = newsletterRepository.save(NewsletterFixture.createNewsletter(category.getId(), detail.getId(), name, "email"));
        newsletterSubscriptionCountRepository.save(NewsletterFixture.createSubscriptionCount(newsletter.getId(), count));
    }
}
