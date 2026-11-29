package me.bombom.api.v1.notice.dto;

import java.time.LocalDateTime;
import me.bombom.api.v1.notice.domain.Notice;
import me.bombom.api.v1.notice.domain.NoticeCategory;

public record GetNoticeDetailResponse(
        String title,
        NoticeCategory noticeCategory,
        String content,
        LocalDateTime createdAt,
        @lombok.With java.util.List<NoticeTranslationItem> translations
) {

    public GetNoticeDetailResponse(String title, NoticeCategory noticeCategory, String content, LocalDateTime createdAt) {
        this(title, noticeCategory, content, createdAt, java.util.List.of());
    }

    public static GetNoticeDetailResponse from(Notice notice) {
        return new GetNoticeDetailResponse(
                notice.getTitle(),
                notice.getNoticeCategory(),
                notice.getContent(),
                notice.getCreatedAt());
    }
}
