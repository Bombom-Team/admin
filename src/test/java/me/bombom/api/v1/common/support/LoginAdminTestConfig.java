package me.bombom.api.v1.common.support;

import java.util.List;
import me.bombom.api.v1.common.resolver.LoginMember;
import me.bombom.api.v1.member.domain.Member;
import me.bombom.api.v1.member.enums.Gender;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

// @LoginMember 파라미터에 id가 LOGIN_ADMIN_ID인 어드민을 넣어주는 컨트롤러 테스트용 설정
@TestConfiguration
public class LoginAdminTestConfig implements WebMvcConfigurer {

    public static final long LOGIN_ADMIN_ID = 1L;

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(0, new HandlerMethodArgumentResolver() {
            @Override
            public boolean supportsParameter(MethodParameter parameter) {
                return parameter.hasParameterAnnotation(LoginMember.class)
                        && parameter.getParameterType().equals(Member.class);
            }

            @Override
            public Object resolveArgument(
                    MethodParameter parameter,
                    ModelAndViewContainer mavContainer,
                    NativeWebRequest webRequest,
                    WebDataBinderFactory binderFactory) {
                return Member.builder()
                        .id(LOGIN_ADMIN_ID)
                        .provider("local")
                        .providerId("local")
                        .email("local@bombom.me")
                        .nickname("local-admin")
                        .gender(Gender.MALE)
                        .roleId(2L)
                        .build();
            }
        });
    }
}
