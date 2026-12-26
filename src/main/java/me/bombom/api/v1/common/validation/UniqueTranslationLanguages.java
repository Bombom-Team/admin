package me.bombom.api.v1.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = UniqueTranslationLanguages.Validator.class)
public @interface UniqueTranslationLanguages {
    String message() default "같은 언어의 번역은 한 번만 입력할 수 있습니다.";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<UniqueTranslationLanguages, List<? extends LocalizedItem>> {
        @Override
        public boolean isValid(List<? extends LocalizedItem> items, ConstraintValidatorContext context) {
            if (items == null) {
                return true;
            }
            Set<String> languages = new HashSet<>();
            for (LocalizedItem item : items) {
                if (item != null && item.language() != null && !languages.add(item.language())) {
                    return false;
                }
            }
            return true;
        }
    }
}
