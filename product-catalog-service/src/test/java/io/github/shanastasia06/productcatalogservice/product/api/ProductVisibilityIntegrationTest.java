package io.github.shanastasia06.productcatalogservice.product.api;

import io.github.shanastasia06.productcatalogservice.TestcontainersConfiguration;
import io.github.shanastasia06.productcatalogservice.category.api.CategoryRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ProductVisibilityIntegrationTest {
    private static final String PRODUCTS = "/api/v1/products";
    private static final String CATEGORIES = "/api/v1/categories";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    @DisplayName("DRAFT for anonym - 404 and admin - 200")
    void draftProduct_isHiddenFromAnonymous_andVisibleToAdmin() throws Exception {
        UUID productId = createDraftProduct(createCategory());

        mockMvc.perform(get(PRODUCTS + "/{id}", productId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));

        mockMvc.perform(get(PRODUCTS + "/{id}", productId).with(jwtWithRole("ROLE_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(productId.toString()))
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    @DisplayName("Search by category")
    void search_anonymousSeesNothing_adminSeesDraft() throws Exception {
        UUID categoryId = createCategory();
        UUID productId = createDraftProduct(categoryId);

        mockMvc.perform(get(PRODUCTS).param("categoryId", categoryId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get(PRODUCTS).param("categoryId", categoryId.toString())
                        .with(jwtWithRole("ROLE_ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(productId.toString()));
    }

    @Test
    @DisplayName("Lifecycle with cache")
    void lifecycle_cacheNeverLeaksVisibilityAcrossStatusChanges() throws Exception {
        UUID productId = createDraftProduct(createCategory());

        // admin GET fills the cache with the DRAFT
        mockMvc.perform(get(PRODUCTS + "/{id}", productId).with(jwtWithRole("ROLE_ADMIN")))
                .andExpect(status().isOk());

        // anonymous is served from the same cached copy but must get 404
        mockMvc.perform(get(PRODUCTS + "/{id}", productId))
                .andExpect(status().isNotFound());

        // activate: cache is evicted, product becomes public
        mockMvc.perform(post(PRODUCTS + "/{id}/activate", productId).with(jwtWithRole("ROLE_ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get(PRODUCTS + "/{id}", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        // archive: cache is evicted, product is hidden again
        mockMvc.perform(post(PRODUCTS + "/{id}/archive", productId).with(jwtWithRole("ROLE_ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get(PRODUCTS + "/{id}", productId))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("USER role is treated as PUBLIC")
    void userToken_getsNotFoundForDraft() throws Exception {
        UUID productId = createDraftProduct(createCategory());

        mockMvc.perform(get(PRODUCTS + "/{id}", productId).with(jwtWithRole("ROLE_USER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
    }

    @Test
    @DisplayName("Hidden & missing products look identical")
    void hiddenProduct_responseMatchesMissingProduct() throws Exception {
        UUID hiddenId = createDraftProduct(createCategory());
        UUID missingId = UUID.randomUUID();

        MockHttpServletResponse hidden = mockMvc.perform(get(PRODUCTS + "/{id}", hiddenId))
                .andReturn().getResponse();
        MockHttpServletResponse missing = mockMvc.perform(get(PRODUCTS + "/{id}", missingId))
                .andReturn().getResponse();

        assertThat(hidden.getStatus()).isEqualTo(missing.getStatus()).isEqualTo(404);

        JsonNode hiddenBody = jsonMapper.readTree(hidden.getContentAsString());
        JsonNode missingBody = jsonMapper.readTree(missing.getContentAsString());

        assertThat(hiddenBody.get("code").asText()).isEqualTo(missingBody.get("code").asText());
        assertThat(normalize(hiddenBody.get("message").asText(), hiddenId))
                .isEqualTo(normalize(missingBody.get("message").asText(), missingId));
    }

    /** the message contains the requested id, so it is replaced by a placeholder
    * before comparing. Everything else in the message must match exactly **/
    private static String normalize(String message, UUID id) {
        return message.replace(id.toString(), "<id>");
    }

    private static RequestPostProcessor jwtWithRole(String role) {
        return SecurityMockMvcRequestPostProcessors.jwt()
                .authorities(new SimpleGrantedAuthority(role));
    }

    private UUID createCategory() throws Exception {
        String suffix = UUID.randomUUID().toString();
        String response = mockMvc.perform(post(CATEGORIES)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(new CategoryRequest(
                                "Category " + suffix, "cat-" + suffix, "Test category")))
                        .with(jwtWithRole("ROLE_ADMIN")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(jsonMapper.readTree(response).get("id").asText());
    }

    private UUID createDraftProduct(UUID categoryId) throws Exception {
        String sku = "SKU-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String payload = jsonMapper.writeValueAsString(new ProductRequest(
                sku, "Visibility Product", "Test description",
                new MoneyRequest("149.99", "USD"), categoryId, Map.of("color", "silver")));

        String response = mockMvc.perform(post(PRODUCTS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload)
                        .with(jwtWithRole("ROLE_ADMIN")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(jsonMapper.readTree(response).get("id").asText());
    }
}
