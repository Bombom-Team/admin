package me.bombom.api.v1.newsletter.service;

import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorContextKeys;
import me.bombom.api.v1.common.exception.ErrorDetail;
import me.bombom.api.v1.newsletter.domain.Category;
import me.bombom.api.v1.newsletter.domain.Newsletter;
import me.bombom.api.v1.newsletter.domain.NewsletterDetail;
import me.bombom.api.v1.newsletter.domain.NewsletterPreviousPolicy;
import me.bombom.api.v1.newsletter.dto.CreateNewsletterRequest;
import me.bombom.api.v1.newsletter.dto.GetNewsletterResponse;
import me.bombom.api.v1.newsletter.dto.GetNewsletterSummaryResponse;
import me.bombom.api.v1.newsletter.dto.GetNewslettersRequest;
import me.bombom.api.v1.newsletter.dto.UpdateNewsletterRequest;
import me.bombom.api.v1.newsletter.dto.UpdateNewsletterStatusRequest;
import me.bombom.api.v1.newsletter.repository.CategoryRepository;
import me.bombom.api.v1.newsletter.repository.NewsletterDetailRepository;
import me.bombom.api.v1.newsletter.repository.NewsletterPreviousPolicyRepository;
import me.bombom.api.v1.newsletter.repository.NewsletterRepository;
import me.bombom.api.v1.newsletter.repository.NewsletterSubscriptionCountRepository;
import me.bombom.api.v1.subscribe.domain.NewsletterSubscriptionCount;

import me.bombom.api.v1.newsletter.repository.NewsletterTranslationRepository;
import me.bombom.api.v1.newsletter.domain.NewsletterTranslation;
import me.bombom.api.v1.newsletter.dto.NewsletterTranslationItem;
import me.bombom.api.v1.newsletter.dto.NewsletterTranslationPatch;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import me.bombom.api.v1.newsletter.domain.NewsletterVerification;
import me.bombom.api.v1.newsletter.repository.NewsletterVerificationRepository;
import java.util.Locale;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NewsletterService {

    private static final int LONG_TERM_SUSPENSION_MONTHS = 6;

    private final NewsletterTranslationRepository translationRepository;
    private final NewsletterVerificationRepository verificationRepository;
    private final Clock clock;
    private final NewsletterRepository newsletterRepository;
    private final NewsletterDetailRepository newsletterDetailRepository;
    private final NewsletterPreviousPolicyRepository newsletterPreviousPolicyRepository;
    private final NewsletterSubscriptionCountRepository newsletterSubscriptionCountRepository;
    private final CategoryRepository categoryRepository;

    @Transactional(isolation = Isolation.SERIALIZABLE)
    public Long create(CreateNewsletterRequest request) {
        Category category = categoryRepository.findByName(request.category())
                .orElseThrow(() -> new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                        .addContext("category", request.category()));
        validateSenderEmail(request.email(), null);
        NewsletterDetail newsletterDetail = newsletterDetailRepository.save(request.toDetailEntity());

        Newsletter newsletter = newsletterRepository.save(request.toNewsletterEntity(newsletterDetail.getId(), category.getId()));
        updateVerificationEmails(newsletter, request.email(), request.verificationEmails());
        saveTranslations(newsletter.getId(), request.translations());
        newsletterPreviousPolicyRepository.save(request.toNewsletterPreviousPolicy(newsletter.getId()));
        newsletterSubscriptionCountRepository.save(NewsletterSubscriptionCount.from(newsletter.getId()));
        return newsletter.getId();
    }

    public List<GetNewsletterSummaryResponse> getNewsletters(GetNewslettersRequest request) {
        return newsletterRepository.findNewsletters(request, suspensionThreshold());
    }

    public GetNewsletterResponse getNewsletterDetail(Long id) {
        return newsletterRepository.findNewsletter(id, suspensionThreshold())
                .map(response -> response.withTranslations(translationRepository.findAllByNewsletterIdOrderByLanguage(id)
                        .stream().map(NewsletterTranslationItem::from).toList()))
                .map(response -> response.withVerificationEmails(verificationRepository.findAllByNewsletterIdOrderByEmail(id)
                        .stream()
                        .map(NewsletterVerification::getEmail)
                        .toList()))
                .orElseThrow(() -> new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                        .addContext(ErrorContextKeys.ENTITY_TYPE, "newsletter")
                        .addContext(ErrorContextKeys.OPERATION, "getNewsletter"));
    }

    @Transactional(isolation = Isolation.SERIALIZABLE)
    public void update(Long id, UpdateNewsletterRequest request) {
        Newsletter newsletter = findNewsletter(id);
        NewsletterDetail newsletterDetail = findNewsletterDetail(newsletter.getDetailId());

        if (request.email() != null && !request.email().equals(newsletter.getEmail())) {
            validateSenderEmail(request.email(), id);
        }
        updateVerificationEmails(newsletter, request.email(), request.verificationEmails());
        patchTranslations(id, request.translations());
        Long categoryId = resolveCategoryId(request.category());

        newsletter.update(
                request.name(),
                request.description(),
                request.imageUrl(),
                request.email(),
                categoryId
        );

        newsletterDetail.update(
                request.mainPageUrl(),
                request.subscribeUrl(),
                request.issueCycle(),
                request.sender(),
                request.previousNewsletterUrl(),
                request.previousAllowed(),
                request.subscribeMethod()
        );

        NewsletterPreviousPolicy policy = findNewsletterPreviousPolicy(newsletter.getId());
        policy.update(
                request.previousStrategy(),
                request.previousFixedCount(),
                request.previousRecentCount(),
                request.previousExposureRatio()
        );
    }

    @Transactional
    public void updateStatus(Long id, UpdateNewsletterStatusRequest request) {
        Newsletter newsletter = findNewsletter(id);
        newsletter.updateStatus(request.status(), request.suspendedAt());
    }

    // TODO: 추후에 휴재, 폐간 처리로 해야할 듯
    @Transactional
    public void delete(Long id) {
        Newsletter newsletter = findNewsletter(id);

        verificationRepository.deleteByNewsletterId(id);
        newsletterSubscriptionCountRepository.deleteByNewsletterId(id);
        newsletterPreviousPolicyRepository.deleteByNewsletterId(id);
        newsletterRepository.delete(newsletter);
        newsletterDetailRepository.deleteById(newsletter.getDetailId());
    }

    private void validateSenderEmail(String email, Long excludedId) {
        if (email == null || email.isBlank()) {
            throw new CIllegalArgumentException(ErrorDetail.INVALID_INPUT_VALUE).addContext("field", "email");
        }
        if (newsletterRepository.isSenderEmailInUse(email, excludedId)) {
            throw new CIllegalArgumentException(ErrorDetail.NEWSLETTER_SENDER_EMAIL_IN_USE).addContext("email", email);
        }
    }

    private void updateVerificationEmails(Newsletter newsletter, String primaryEmail, List<String> verificationEmails) {
        Long id = newsletter.getId();
        if (primaryEmail != null && verificationRepository.existsByEmailIgnoreCaseAndNewsletterIdNot(primaryEmail, id)) {
            throw new CIllegalArgumentException(ErrorDetail.DUPLICATE_EMAIL).addContext("email", primaryEmail);
        }
        if (verificationEmails == null) {
            return;
        }
        List<String> emails = verificationEmails.stream()
                .map(email -> email.toLowerCase(Locale.ROOT))
                .distinct()
                .toList();
        verificationRepository.deleteByNewsletterId(id);
        for (String email : emails) {
            if (verificationRepository.existsByEmailIgnoreCaseAndNewsletterIdNot(email, id)
                    || newsletterRepository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
                throw new CIllegalArgumentException(ErrorDetail.DUPLICATE_EMAIL).addContext("email", email);
            }
            verificationRepository.save(new NewsletterVerification(id, email));
        }
    }

    private void patchTranslations(Long id, List<NewsletterTranslationPatch> translations) {
        if (translations == null) {
            return;
        }
        for (NewsletterTranslationPatch patch : translations) {
            if (!patch.isNamePresent() && !patch.isDescriptionPresent()) {
                continue;
            }
            var existing = translationRepository.findByNewsletterIdAndLanguage(id, patch.language());
            var row = existing.orElseGet(() -> new NewsletterTranslation(id, patch.language(), null, null));
            String name = patch.isNamePresent() ? patch.getName() : row.getName();
            String description = patch.isDescriptionPresent() ? patch.getDescription() : row.getDescription();
            if (name == null && description == null) {
                existing.ifPresent(translationRepository::delete);
            } else {
                row.update(name, description);
                translationRepository.save(row);
            }
        }
    }

    private void saveTranslations(Long id, List<NewsletterTranslationItem> translations) {
        if (translations == null) {
            return;
        }
        for (NewsletterTranslationItem item : translations) {
            if (item.name() == null && item.description() == null) {
                continue;
            }
            NewsletterTranslation row = translationRepository.findByNewsletterIdAndLanguage(id, item.language())
                    .orElseGet(() -> new NewsletterTranslation(id, item.language(), null, null));
            row.update(item.name(), item.description());
            translationRepository.save(row);
        }
    }

    private LocalDate suspensionThreshold() {
        return LocalDate.now(clock).minusMonths(LONG_TERM_SUSPENSION_MONTHS);
    }

    private Newsletter findNewsletter(Long id) {
        return newsletterRepository.findById(id)
                .orElseThrow(() -> new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                        .addContext("newsletterId", id));
    }

    private NewsletterDetail findNewsletterDetail(Long id) {
        return newsletterDetailRepository.findById(id)
                .orElseThrow(() -> new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                        .addContext("detailId", id));
    }

    private NewsletterPreviousPolicy findNewsletterPreviousPolicy(Long newsletterId) {
        return newsletterPreviousPolicyRepository.findByNewsletterId(newsletterId)
                .orElseThrow(() -> new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                        .addContext("newsletterId", newsletterId));
    }

    private Long resolveCategoryId(String categoryName) {
        if (categoryName == null) {
            return null;
        }
        return categoryRepository.findByName(categoryName)
                .orElseThrow(() -> new CIllegalArgumentException(ErrorDetail.ENTITY_NOT_FOUND)
                        .addContext("category", categoryName))
                .getId();
    }
}
