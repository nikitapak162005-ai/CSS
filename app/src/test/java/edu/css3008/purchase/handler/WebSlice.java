package edu.css3008.purchase.handler;

import edu.css3008.purchase.config.SecurityConfiguration;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

/**
 * The web layer for @WebMvcTest: controllers, error advice, and the real security rules.
 * No database and no service beans; each test mocks the services.
 */
@SpringBootConfiguration
@Import({PurchaseRequestController.class, AuthController.class, ApiErrors.class,
        SecurityErrors.class, SecurityConfiguration.class, CorrelationFilter.class})
class WebSlice {
    /** A checked token for the junior dev user. Nothing is signed; the filter trusts this test token. */
    static RequestPostProcessor requester() {
        return jwt().jwt(token -> token.subject("aliya"))
                .authorities(new SimpleGrantedAuthority("ROLE_REQUESTER"));
    }

    /** A checked token for the senior dev user. */
    static RequestPostProcessor approver() {
        return jwt().jwt(token -> token.subject("timur"))
                .authorities(new SimpleGrantedAuthority("ROLE_APPROVER"));
    }
}
