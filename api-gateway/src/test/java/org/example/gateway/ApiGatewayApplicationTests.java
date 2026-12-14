package org.example.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "spring.cloud.discovery.enabled=false"
})
class ApiGatewayApplicationTests {

    @MockitoBean
    private ReactiveJwtDecoder reactiveJwtDecoder;

    @Autowired
    private RouteLocator routeLocator;

    @Test
    void contextLoadsAndRegistersAllExtractedMicroserviceRoutes() {
        List<Route> routes = routeLocator.getRoutes().collectList().block();
        assertThat(routes).isNotNull();

        List<String> routeIds = routes.stream().map(Route::getId).toList();
        assertThat(routeIds).containsExactly(
                "auth-service-auth",
                "auth-service-admins",
                "payroll-service-salary-structure",
                "payroll-service-payroll",
                "employee-service-employees",
                "employee-service-departments",
                "attendance-service-attendance",
                "attendance-service-holidays",
                "leave-service-leaves"
        );
        assertThat(routeIds).noneMatch(id -> id.startsWith("monolith-"));
    }
}
