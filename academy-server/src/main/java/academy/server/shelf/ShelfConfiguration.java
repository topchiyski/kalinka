package academy.server.shelf;

import academy.shelf.ShelfApi;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;

/**
 * Brings the Shelf into the server.
 * Every request under {@code /shelf} goes to {@link ShelfApi} through {@link ShelfFilter}, right
 * after the localhost guard; it carries no {@code @Configuration}, so only the server's explicit
 * {@code @Import} registers it, never the component scan, and the Shelf is never served by
 * accident.
 */
public class ShelfConfiguration {

    // After the guard (the highest precedence), in the slot the Shelf's bug filter had.
    private static final int ORDER = Ordered.HIGHEST_PRECEDENCE + 10;

    @Bean
    FilterRegistrationBean<ShelfFilter> shelfFilter() {
        var registration = new FilterRegistrationBean<>(new ShelfFilter(new ShelfApi()));
        // "/shelf/*" also matches "/shelf" itself.
        registration.addUrlPatterns("/shelf/*");
        registration.setOrder(ORDER);
        return registration;
    }
}
