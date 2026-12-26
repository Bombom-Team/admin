package me.bombom.api.v1.newsletter.repository;

import java.util.List;
import me.bombom.api.v1.newsletter.domain.NewsletterVerification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface NewsletterVerificationRepository extends JpaRepository<NewsletterVerification, Long> {

    List<NewsletterVerification> findAllByNewsletterIdOrderByEmail(Long newsletterId);

    @Query("""
            SELECT CASE WHEN COUNT(v) > 0 THEN TRUE ELSE FALSE END FROM NewsletterVerification v
            WHERE LOWER(TRIM(v.email)) = LOWER(:email)
              AND (:excludedId IS NULL OR v.newsletterId <> :excludedId)
            """)
    boolean isVerificationEmailInUse(String email, Long excludedId);

    void deleteByNewsletterId(Long newsletterId);
}
