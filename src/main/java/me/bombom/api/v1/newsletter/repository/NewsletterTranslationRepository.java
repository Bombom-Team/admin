package me.bombom.api.v1.newsletter.repository;

import java.util.Optional;
import java.util.List;
import me.bombom.api.v1.newsletter.domain.NewsletterTranslation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NewsletterTranslationRepository extends JpaRepository<NewsletterTranslation, Long> {

    List<NewsletterTranslation> findAllByNewsletterIdOrderByLanguage(Long id);

    Optional<NewsletterTranslation> findByNewsletterIdAndLanguage(Long newsletterId, String language);
}
