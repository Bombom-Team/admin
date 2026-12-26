package me.bombom.api.v1.article.dto;

import java.time.LocalDateTime;

// 본문(mediumtext)을 읽지 않도록 목록 표시에 필요한 컬럼만 담는다
public record ArticleSummary(
        Long id,
        Long newsletterId,
        String title,
        LocalDateTime arrivedDateTime
) {
}
