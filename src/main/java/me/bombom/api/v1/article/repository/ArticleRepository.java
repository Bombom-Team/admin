package me.bombom.api.v1.article.repository;

import java.util.List;
import me.bombom.api.v1.article.domain.Article;
import me.bombom.api.v1.article.dto.ArticleSummary;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ArticleRepository extends JpaRepository<Article, Long> {

    // (member_id, arrived_date_time DESC, id) 인덱스 순서와 같게 정렬한다
    @Query("""
            SELECT new me.bombom.api.v1.article.dto.ArticleSummary(a.id, a.newsletterId, a.title, a.arrivedDateTime)
            FROM Article a
            WHERE a.memberId = :memberId
            ORDER BY a.arrivedDateTime DESC, a.id ASC
            """)
    List<ArticleSummary> findRecentSummariesByMemberId(@Param("memberId") Long memberId, Pageable pageable);
}
