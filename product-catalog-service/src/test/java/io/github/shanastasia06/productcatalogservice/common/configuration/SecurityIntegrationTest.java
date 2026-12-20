package io.github.shanastasia06.productcatalogservice.common.configuration;

import io.github.shanastasia06.productcatalogservice.TestcontainersConfiguration;
import io.github.shanastasia06.productcatalogservice.category.api.CategoryRequest;
import io.github.shanastasia06.productcatalogservice.product.api.MoneyRequest;
import io.github.shanastasia06.productcatalogservice.product.api.ProductRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SecurityIntegrationTest {
    private static final UUID SOME_ID = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @ParameterizedTest(name = "anonymous GET {0} -> 200")
    @ValueSource(strings = {"/api/v1/products", "/api/v1/categories"})
    void anonymousGet_isAllowed(String path) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().isOk());
    }

    @ParameterizedTest(name = "anonymous {0} {1} -> 401")
    @MethodSource("writeEndpoints")
    void anonymousWrite_returns401(HttpMethod method, String path) throws Exception {
        mockMvc.perform(request(method, path, SOME_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @ParameterizedTest(name = "USER {0} {1} -> 403")
    @MethodSource("writeEndpoints")
    void userWrite_returns403(HttpMethod method, String path) throws Exception {
        mockMvc.perform(request(method, path, SOME_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
                        .with(jwtWithRole("ROLE_USER")))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void adminCanCreateProduct() throws Exception {
        UUID categoryId = createCategoryAsAdmin();

        String payload = jsonMapper.writeValueAsString(new ProductRequest(
                "SKU-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                "Admin Product",
                "Created by admin",
                new MoneyRequest("49.99", "USD"),
                categoryId,
                Map.of("color", "red")
        ));

        mockMvc.perform(post("/api/v1/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload)
                        .with(jwtWithRole("ROLE_ADMIN")))
                .andExpect(status().isCreated());
    }

    @Test
    void anonymousHealth_isAllowed() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    // garbage token goes through the oauth2ResourceServer entry point
    @Test
    void invalidToken_returnsJson401() throws Exception {
        mockMvc.perform(get("/api/v1/products")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    static Stream<Arguments> writeEndpoints() {
        return Stream.of(
                Arguments.of(HttpMethod.POST, "/api/v1/products"),
                Arguments.of(HttpMethod.PUT, "/api/v1/products/{id}"),
                Arguments.of(HttpMethod.DELETE, "/api/v1/products/{id}"),
                Arguments.of(HttpMethod.POST, "/api/v1/categories"),
                Arguments.of(HttpMethod.PUT, "/api/v1/categories/{id}"),
                Arguments.of(HttpMethod.DELETE, "/api/v1/categories/{id}")
        );
    }

    private static MockHttpServletRequestBuilder request(HttpMethod method, String path, UUID id) {
        return MockMvcRequestBuilders.request(method, path, id);
    }

    private static RequestPostProcessor jwtWithRole(String role) {
        return SecurityMockMvcRequestPostProcessors.jwt()
                .authorities(new SimpleGrantedAuthority(role));
    }

    private UUID createCategoryAsAdmin() throws Exception {
        String suffix = UUID.randomUUID().toString();
        String response = mockMvc.perform(post("/api/v1/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(new CategoryRequest(
                                "Category " + suffix, "cat-" + suffix, "desc")))
                        .with(jwtWithRole("ROLE_ADMIN")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(jsonMapper.readTree(response).get("id").asText());
    }
}
