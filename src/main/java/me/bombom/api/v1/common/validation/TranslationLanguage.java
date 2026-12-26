package me.bombom.api.v1.common.validation;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import me.bombom.api.v1.common.translation.SupportedTranslationLanguage;

@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = TranslationLanguage.Validator.class)
public @interface TranslationLanguage {
    String message() default "지원하지 않는 번역 언어입니다.";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<TranslationLanguage, String> {
        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            return SupportedTranslationLanguage.supports(value);
        }
    }
}
