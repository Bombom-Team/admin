package me.bombom.api.v1.notice.dto;

import me.bombom.api.v1.common.validation.LocalizedItem;
import me.bombom.api.v1.common.validation.TranslationLanguage;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonSetter;
import lombok.Getter;

@Getter
public class NoticeTranslationPatch implements LocalizedItem {

    @TranslationLanguage
    @com.fasterxml.jackson.annotation.JsonProperty("language")
    private String language;

    @Size(max = 255) @Pattern(regexp = "(?s).*\\S.*")
    private String title;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean titlePresent;

    @Pattern(regexp = "(?s).*\\S.*")
    private String content;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean contentPresent;

    @Override
    public String language() {
        return language;
    }

    @JsonSetter("title")
    public void setTitle(String value) {
        titlePresent = true;
        title = value;
    }

    @JsonSetter("content")
    public void setContent(String value) {
        contentPresent = true;
        content = value;
    }
}
