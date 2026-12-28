package me.bombom.api.v1.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import jakarta.servlet.http.HttpSession;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.session.web.http.CookieSerializer;
import org.springframework.session.web.http.CookieSerializer.CookieValue;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.support.AnnotationConfigWebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class SecurityConfigTest {

    private static final String ALLOWED_ORIGIN_PROPERTY = "cors.allowed-origin-patterns=https://admin.example.com";

    @ParameterizedTest
    @ValueSource(strings = {"local", "prod,admin"})
    void 비로그인은_모든_API와_운영경로에서_차단한다(String profile) throws Exception {
        // given
        try (var context = createContext(profile)) {
            MockMvc mockMvc = createMockMvc(context);
            List<ApiRoute> routes = getRoutes(context);

            // when & then
            assertAccess(mockMvc, routes, request -> request, 403);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "prod,admin"})
    void 일반회원은_모든_API와_운영경로에서_차단한다(String profile) throws Exception {
        // given
        try (var context = createContext(profile)) {
            MockMvc mockMvc = createMockMvc(context);
            List<ApiRoute> routes = getRoutes(context);

            // when & then
            assertAccess(mockMvc, routes, user("member").roles("1"), 403);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "prod,admin"})
    void 관리자는_모든_API와_운영경로의_권한검사를_통과한다(String profile) throws Exception {
        // given
        try (var context = createContext(profile)) {
            MockMvc mockMvc = createMockMvc(context);
            List<ApiRoute> routes = getRoutes(context);

            // when & then
            assertAccess(mockMvc, routes, user("admin").roles("2"), 200);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "prod,admin"})
    void 비로그인_요청을_차단할_때_세션을_만들지_않는다(String profile) throws Exception {
        // given
        try (var context = createContext(profile)) {
            MockMvc mockMvc = createMockMvc(context);

            // when
            var result = mockMvc.perform(get("/").header("User-Agent", "ELB-HealthChecker/2.0"))
                    .andReturn();
            HttpSession session = result.getRequest().getSession(false);

            // then
            assertThat(result.getResponse().getStatus()).isEqualTo(403);
            assertThat(session).isNull();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"DELETE", "PUT", "PATCH", "GET"})
    void 설정한_Origin의_사전_요청은_허용한다(String method) throws Exception {
        // given
        try (var context = createContext("prod,admin", ALLOWED_ORIGIN_PROPERTY)) {
            MockMvc mockMvc = createMockMvc(context);

            // when
            var response = mockMvc.perform(preflight("https://admin.example.com", method))
                    .andReturn()
                    .getResponse();

            // then
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getHeader("Access-Control-Allow-Origin")).isEqualTo("https://admin.example.com");
            assertThat(response.getHeader("Access-Control-Allow-Credentials")).isEqualTo("true");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://evil.example", "https://other.example.com", "http://localhost:3000"})
    void 허용하지_않은_Origin의_사전_요청은_거절한다(String origin) throws Exception {
        // given
        try (var context = createContext("prod,admin", ALLOWED_ORIGIN_PROPERTY)) {
            MockMvc mockMvc = createMockMvc(context);

            // when
            var response = mockMvc.perform(preflight(origin, "DELETE"))
                    .andReturn()
                    .getResponse();

            // then
            assertThat(response.getStatus()).isEqualTo(403);
            assertThat(response.getHeader("Access-Control-Allow-Origin")).isNull();
        }
    }

    @Test
    void 허용_Origin_설정이_없으면_어떤_Origin도_허용하지_않는다() throws Exception {
        // given
        try (var context = createContext("prod,admin")) {
            MockMvc mockMvc = createMockMvc(context);

            // when
            var response = mockMvc.perform(preflight("https://admin.example.com", "DELETE"))
                    .andReturn()
                    .getResponse();

            // then
            assertThat(response.getStatus()).isEqualTo(403);
            assertThat(response.getHeader("Access-Control-Allow-Origin")).isNull();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:3000", "http://localhost:5173", "http://127.0.0.1:3000"})
    void 로컬_설정이면_localhost의_모든_포트를_허용한다(String origin) throws Exception {
        // given
        try (var context = createContext("local", "cors.allowed-origin-patterns=http://localhost:[*], http://127.0.0.1:[*]")) {
            MockMvc mockMvc = createMockMvc(context);

            // when
            var response = mockMvc.perform(preflight(origin, "DELETE"))
                    .andReturn()
                    .getResponse();

            // then
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getHeader("Access-Control-Allow-Origin")).isEqualTo(origin);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"local", "prod,admin"})
    void 세션_쿠키는_SameSite_Lax로_발급한다(String profile) {
        // given
        try (var context = createContext(profile)) {
            CookieSerializer serializer = context.getBean(CookieSerializer.class);
            MockHttpServletResponse response = new MockHttpServletResponse();

            // when
            serializer.writeCookieValue(
                    new CookieValue(new MockHttpServletRequest(), response, "session-id"));

            // then
            assertThat(response.getHeader("Set-Cookie")).contains("SameSite=Lax");
        }
    }

    private RequestBuilder preflight(String origin, String method) {
        return options("/admin/api/v1/inquiries/rooms/1")
                .header("Origin", origin)
                .header("Access-Control-Request-Method", method);
    }

    private AnnotationConfigWebApplicationContext createContext(String profile, String... extraProperties) {
        var context = new AnnotationConfigWebApplicationContext();
        context.setServletContext(new MockServletContext());
        TestPropertyValues.of(
                "spring.profiles.active=" + profile,
                "server.servlet.session.cookie.name=TEST_SESSION",
                "server.servlet.session.cookie.domain=localhost",
                "server.servlet.session.cookie.max-age=7d"
        ).and(extraProperties).applyTo(context);
        context.register(SecurityTestConfiguration.class);
        context.refresh();
        return context;
    }

    private MockMvc createMockMvc(AnnotationConfigWebApplicationContext context) {
        return MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    private List<ApiRoute> getRoutes(AnnotationConfigWebApplicationContext context) throws Exception {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(RestController.class));
        var inspector = new MappingInspector();
        inspector.setApplicationContext(context);
        inspector.afterPropertiesSet();
        List<ApiRoute> routes = new ArrayList<>();
        for (var definition : scanner.findCandidateComponents("me.bombom.api.v1")) {
            Class<?> controller = Class.forName(definition.getBeanClassName());
            for (Method method : controller.getDeclaredMethods()) {
                RequestMappingInfo mapping = inspector.mapping(method, controller);
                if (mapping == null) {
                    continue;
                }
                for (String path : mapping.getPatternValues()) {
                    for (RequestMethod verb : mapping.getMethodsCondition().getMethods()) {
                        routes.add(new ApiRoute(HttpMethod.valueOf(verb.name()), path));
                    }
                }
            }
        }
        assertThat(routes).isNotEmpty();
        List<String> infrastructurePaths = List.of(
                "/swagger-ui/index.html", "/v3/api-docs", "/actuator/health",
                "/admin/v3/api-docs", "/admin/swagger-ui/index.html", "/admin/swagger-ui.html",
                "/admin/api-docs/openapi.json", "/actuator/prometheus", "/future/api", "/logout"
        );
        infrastructurePaths.forEach(path -> routes.add(new ApiRoute(HttpMethod.GET, path)));
        return routes;
    }

    private void assertAccess(
            MockMvc mockMvc,
            List<ApiRoute> routes,
            RequestPostProcessor identity,
            int expectedStatus) throws Exception {
        for (ApiRoute route : routes) {
            String path = route.path().replaceAll("\\{[^}]+}", "1");
            int status = mockMvc.perform(request(route.method(), path).with(identity))
                    .andReturn()
                    .getResponse()
                    .getStatus();
            assertThat(status).as("%s %s", route.method(), route.path()).isEqualTo(expectedStatus);
        }
    }

    private record ApiRoute(
            HttpMethod method,
            String path
    ) {
    }

    private static class MappingInspector extends RequestMappingHandlerMapping {

        RequestMappingInfo mapping(Method method, Class<?> controller) {
            return getMappingForMethod(method, controller);
        }
    }

    @Configuration
    @EnableWebMvc
    @Import({SecurityConfig.class, AuthorizationProbe.class})
    static class SecurityTestConfiguration {

        @Bean
        static ConversionService conversionService() {
            return new ApplicationConversionService();
        }
    }

    // Business handlers are replaced so authorization checks cannot read or mutate application data.
    @RestController
    static class AuthorizationProbe {

        @RequestMapping("/**")
        ProbeResponse probe() {
            return new ProbeResponse("authorized");
        }
    }

    record ProbeResponse(
            String status
    ) {
    }
}
