package me.bombom.api.v1.notice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import me.bombom.api.v1.common.validation.UniqueTranslationLanguages;

public record CreateNoticeRequest(
        @UniqueTranslationLanguages @Valid List<@NotNull NoticeTranslationItem> translations
) {
}
