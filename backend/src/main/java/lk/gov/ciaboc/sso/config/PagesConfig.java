package lk.gov.ciaboc.sso.config;

import java.time.Duration;
import java.util.List;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Serves the built React pages (frontend/dist, copied to static/ by the Dockerfile). */
@Configuration
class PagesConfig implements WebMvcConfigurer {

    /** Addresses handled inside the browser by React. The same list is in frontend/src/App.tsx. */
    private static final List<String> PAGES = List.of("/", "/login", "/change-password", "/account", "/no-access",
            "/signed-out", "/admin", "/admin/**");

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        PAGES.forEach(page -> registry.addViewController(page).setViewName("forward:/index.html"));
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Built files have a content hash in their name, so browsers may keep them for ever.
        registry.addResourceHandler("/assets/**").addResourceLocations("classpath:/static/assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        // Everything else (index.html) is sent again on every visit, so an update is visible at once. File dates are not
        // compared: after going back to an earlier version they are older, and browsers would keep the newer page.
        registry.addResourceHandler("/**").addResourceLocations("classpath:/static/")
                .setUseLastModified(false)
                .setCacheControl(CacheControl.noCache());
    }
}
