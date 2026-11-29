package me.bombom.api.v1.newsletter.dto;

import me.bombom.api.v1.common.validation.LocalizedItem;
import me.bombom.api.v1.common.validation.TranslationLanguage;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonSetter;
import lombok.Getter;

@Getter
public class NewsletterTranslationPatch implements LocalizedItem {

    @TranslationLanguage
    @com.fasterxml.jackson.annotation.JsonProperty("language")
    private String language;

    @Size(max = 255) @Pattern(regexp = "(?s).*\\S.*")
    private String name;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean namePresent;

    @Size(max = 255) @Pattern(regexp = "(?s).*\\S.*")
    private String description;
    @com.fasterxml.jackson.annotation.JsonIgnore
    private boolean descriptionPresent;

    @Override
    public String language() {
        return language;
    }

    @JsonSetter("name")
    public void setName(String value) {
        namePresent = true;
        name = value;
    }

    @JsonSetter("description")
    public void setDescription(String value) {
        descriptionPresent = true;
        description = value;
    }
}
