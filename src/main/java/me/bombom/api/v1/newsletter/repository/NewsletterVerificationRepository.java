package me.bombom.api.v1.newsletter.repository;

import java.util.List;
import me.bombom.api.v1.newsletter.domain.NewsletterVerification;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NewsletterVerificationRepository extends JpaRepository<NewsletterVerification, Long> {

    List<NewsletterVerification> findAllByNewsletterIdOrderByEmail(Long newsletterId);

    boolean existsByEmailIgnoreCaseAndNewsletterIdNot(String email, Long newsletterId);

    void deleteByNewsletterId(Long newsletterId);
}
