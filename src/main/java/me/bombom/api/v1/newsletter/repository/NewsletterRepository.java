package me.bombom.api.v1.newsletter.repository;

import me.bombom.api.v1.newsletter.domain.Newsletter;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface NewsletterRepository extends JpaRepository<Newsletter, Long>, CustomNewsletterRepository {

    @Query("""
            select case when count(n) > 0 then true else false end from Newsletter n
            where lower(trim(n.email)) = lower(:email)
              and (:excludedId is null or n.id <> :excludedId)
            """)
    boolean isSenderEmailInUse(String email, Long excludedId);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    boolean existsByCategoryId(Long categoryId);
}
