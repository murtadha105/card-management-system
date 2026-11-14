package bh.beyonmoney.cardsystem.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Duration;

/**
 * Lets the browser keep the style sheet, the scripts and the logo for a few minutes.
 *
 * Spring Security adds "Cache-Control: no-store" to every answer that has no cache header of its own. That is right
 * for the pages (they show customer data and must not stay in the browser), but it also made the browser download the
 * 96 KB style sheet, the scripts and the logo again on every click, which felt like the page was loading from nothing.
 * Only these three folders of public files get a cache header; every page keeps no-store.
 */
@Configuration
public class StaticResourceCacheConfig implements WebMvcConfigurer {

    private static final CacheControl STATIC_FILES = CacheControl.maxAge(Duration.ofMinutes(10)).cachePublic();

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/css/**").addResourceLocations("classpath:/static/css/").setCacheControl(STATIC_FILES);
        registry.addResourceHandler("/js/**").addResourceLocations("classpath:/static/js/").setCacheControl(STATIC_FILES);
        registry.addResourceHandler("/images/**").addResourceLocations("classpath:/static/images/").setCacheControl(STATIC_FILES);
    }
}
