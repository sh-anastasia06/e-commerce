package io.github.shanastasia06.productcatalogservice.product.api;

import io.github.shanastasia06.productcatalogservice.product.service.Audience;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class AudienceResolver {
    private static final String ADMIN_AUTHORITY = "ROLE_ADMIN";

    public Audience current() {
        Authentication auth  = SecurityContextHolder.getContext().getAuthentication();

        if (auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals(ADMIN_AUTHORITY))) {
            return Audience.ADMIN;
        }
        return Audience.PUBLIC;
    }
}
