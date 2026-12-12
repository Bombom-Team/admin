package me.bombom.api.v1.newsletter.repository;

import java.util.List;
import me.bombom.api.v1.newsletter.domain.NewsletterVerification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface NewsletterVerificationRepository extends JpaRepository<NewsletterVerification, Long> {

    List<NewsletterVerification> findAllByNewsletterIdOrderByEmail(Long newsletterId);

    @Query("""
            select case when count(v) > 0 then true else false end from NewsletterVerification v
            where lower(trim(v.email)) = lower(:email)
              and (:excludedId is null or v.newsletterId <> :excludedId)
            """)
    boolean isVerificationEmailInUse(String email, Long excludedId);

    void deleteByNewsletterId(Long newsletterId);
}
