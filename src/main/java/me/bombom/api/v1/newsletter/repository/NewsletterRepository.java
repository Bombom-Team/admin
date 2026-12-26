package me.bombom.api.v1.newsletter.repository;

import me.bombom.api.v1.newsletter.domain.Newsletter;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface NewsletterRepository extends JpaRepository<Newsletter, Long>, CustomNewsletterRepository {

    @Query("""
            SELECT CASE WHEN COUNT(n) > 0 THEN TRUE ELSE FALSE END FROM Newsletter n
            WHERE LOWER(TRIM(n.email)) = LOWER(:email)
              AND (:excludedId IS NULL OR n.id <> :excludedId)
            """)
    boolean isSenderEmailInUse(String email, Long excludedId);

    boolean existsByCategoryId(Long categoryId);
}
