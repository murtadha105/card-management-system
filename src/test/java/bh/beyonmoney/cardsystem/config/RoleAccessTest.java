package bh.beyonmoney.cardsystem.config;

import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.service.AuditService;
import bh.beyonmoney.cardsystem.staff.AccountStatus;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Controller;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Every address of every staff area is asked for by every role that does not own the area: the answer must be 403.
 * The addresses are read from the controller annotations, so a new page is covered without changing this test.
 * The real security rules are loaded; the controllers are not, so nothing is read from or written to a database.
 */
@WebMvcTest(controllers = RoleAccessTest.NoController.class,
        excludeFilters = @ComponentScan.Filter(type = FilterType.ANNOTATION, classes = ControllerAdvice.class))
@Import(SecurityConfig.class)
class RoleAccessTest {

    static class NoController {
    }

    private static final Map<String, String> OWNER = new LinkedHashMap<>();

    static {
        OWNER.put("/agent", "SUPPORT_AGENT");
        OWNER.put("/cards", "CARDS_TEAM");
        OWNER.put("/fraud", "FRAUD_MANAGER");
        OWNER.put("/operations", "OPERATIONS_MANAGER");
        OWNER.put("/admin", "SYSTEM_ADMIN");
    }

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private StaffAccountRepository staffRepository;
    @MockitoBean
    private AuditService auditService;

    record Route(HttpMethod method, String path) {
    }

    @BeforeEach
    void everySignedInPersonHasAnActiveAccount() {
        StaffAccount staff = mock(StaffAccount.class);
        when(staff.getStatus()).thenReturn(AccountStatus.ACTIVE);
        when(staff.getEmail()).thenReturn("staff@example.com");
        when(staff.getPasswordHash()).thenReturn("hash");
        when(staffRepository.findByEmail(anyString())).thenReturn(Optional.of(staff));
    }

    @Test
    @DisplayName("A role that does not own a staff area is refused with 403 on every address in it")
    void otherRolesAreRefused() throws Exception {
        List<String> wrong = new ArrayList<>();
        int checked = 0;
        for (Route route : routes()) {
            String area = areaOf(route.path());
            if (area == null) {
                continue;
            }
            for (String role : OWNER.values()) {
                if (role.equals(OWNER.get(area))) {
                    continue;
                }
                int status = status(route, role);
                checked++;
                if (status != 403) {
                    wrong.add(role + " " + route.method() + " " + route.path() + " -> " + status);
                }
            }
        }
        System.out.println("RoleAccessTest: " + checked + " refused requests checked");
        assertTrue(checked > 0, "no address was found, the test would prove nothing");
        assertEquals(List.of(), wrong);
    }

    @Test
    @DisplayName("Control: the owner of an area is not refused, so the 403 answers come from the role rules")
    void theOwnerIsNotRefused() throws Exception {
        for (Route route : routes()) {
            String area = areaOf(route.path());
            if (area != null) {
                int status = status(route, OWNER.get(area));
                assertTrue(status != 403, OWNER.get(area) + " was refused on " + route.path());
            }
        }
    }

    @Test
    @DisplayName("Without signing in, every staff address redirects to the sign-in page")
    void visitorsAreSentToSignIn() throws Exception {
        for (Route route : routes()) {
            if (areaOf(route.path()) != null) {
                var result = mvc.perform(request(route.method(), route.path()).with(csrf())).andReturn().getResponse();
                assertEquals(302, result.getStatus(), route.path());
                assertTrue(String.valueOf(result.getRedirectedUrl()).endsWith("/login"), route.path());
            }
        }
    }

    private int status(Route route, String role) throws Exception {
        return mvc.perform(request(route.method(), route.path())
                        .with(user("staff@example.com").roles(role)).with(csrf()))
                .andReturn().getResponse().getStatus();
    }

    private static String areaOf(String path) {
        return OWNER.keySet().stream()
                .filter(area -> path.equals(area) || path.startsWith(area + "/"))
                .findFirst().orElse(null);
    }

    private static List<Route> routes() throws ClassNotFoundException {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new AnnotationTypeFilter(Controller.class));
        List<Route> routes = new ArrayList<>();
        for (var bean : scanner.findCandidateComponents("bh.beyonmoney.cardsystem.controller")) {
            Class<?> type = Class.forName(bean.getBeanClassName());
            RequestMapping base = AnnotatedElementUtils.findMergedAnnotation(type, RequestMapping.class);
            String[] prefixes = base == null || base.path().length == 0 ? new String[]{""} : base.path();
            for (Method method : type.getDeclaredMethods()) {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
                if (mapping == null) {
                    continue;
                }
                String[] paths = mapping.path().length == 0 ? new String[]{""} : mapping.path();
                RequestMethod[] verbs = mapping.method().length == 0
                        ? new RequestMethod[]{RequestMethod.GET} : mapping.method();
                for (String prefix : prefixes) {
                    for (String path : paths) {
                        for (RequestMethod verb : verbs) {
                            routes.add(new Route(HttpMethod.valueOf(verb.name()),
                                    (prefix + path).replaceAll("\\{[^/]+}", "1")));
                        }
                    }
                }
            }
        }
        return routes;
    }
}
