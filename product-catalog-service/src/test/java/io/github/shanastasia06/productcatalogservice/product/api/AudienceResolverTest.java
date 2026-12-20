package io.github.shanastasia06.productcatalogservice.product.api;

import io.github.shanastasia06.productcatalogservice.product.service.Audience;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;

class AudienceResolverTest {
    private final AudienceResolver resolver = new AudienceResolver();

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void noAuthentication_returnsPublic() {
        SecurityContextHolder.clearContext();

        assertThat(resolver.current()).isEqualTo(Audience.PUBLIC);
    }

    @Test
    void userToken_returnsPublic() {
        authenticateWith("ROLE_USER");

        assertThat(resolver.current()).isEqualTo(Audience.PUBLIC);
    }

    @Test
    void adminToken_returnsAdmin() {
        authenticateWith("ROLE_ADMIN");

        assertThat(resolver.current()).isEqualTo(Audience.ADMIN);
    }

    @Test
    void adminAmongOtherAuthorities_returnsAdmin() {
        authenticateWith("ROLE_USER", "ROLE_ADMIN");

        assertThat(resolver.current()).isEqualTo(Audience.ADMIN);
    }

    @Test
    void anonymousToken_returnsPublic() {
        authenticateWith("ROLE_ANONYMOUS");

        assertThat(resolver.current()).isEqualTo(Audience.PUBLIC);
    }

    private void authenticateWith(String... roles) {
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("user", "password", roles));
    }
}
