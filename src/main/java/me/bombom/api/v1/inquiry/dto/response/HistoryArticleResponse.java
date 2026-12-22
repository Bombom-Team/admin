package me.bombom.api.v1.inquiry.dto.response;

import java.time.LocalDateTime;
import me.bombom.api.v1.article.dto.ArticleSummary;

public record HistoryArticleResponse(
        Long articleId,
        String newsletterName,
        String title,
        LocalDateTime arrivedAt
) {

    public static HistoryArticleResponse of(ArticleSummary article, String newsletterName) {
        return new HistoryArticleResponse(article.id(), newsletterName, article.title(), article.arrivedDateTime());
    }
}
