package com.pccoe.placement.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;
import java.time.Duration;

/**
 * Serves the built web app (frontend/dist) from the backend itself, for the single-container demo on Render.
 * The full deployment doesn't set app.frontend-dir: nginx serves the pages there.
 */
@Configuration
@ConditionalOnProperty(name = "app.frontend-dir")
public class FrontendConfig implements WebMvcConfigurer {
    private final String dir;

    public FrontendConfig(@Value("${app.frontend-dir}") String dir) { this.dir = dir.endsWith("/") ? dir : dir + "/"; }

    @Override
    public void addViewControllers(org.springframework.web.servlet.config.annotation.ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/index.html");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // built files have content hashes in their names
        registry.addResourceHandler("/assets/**").addResourceLocations("file:" + dir + "assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        registry.addResourceHandler("/**").addResourceLocations("file:" + dir)
                .setCacheControl(CacheControl.noCache())
                .resourceChain(false)
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String path, Resource location) throws IOException {
                        if (path.startsWith("api/") || path.startsWith("h2-console")) return null;   // unknown API paths stay 404
                        Resource r = location.createRelative(path);
                        if (r.exists() && r.isReadable() && !path.isEmpty()) return r;
                        return new FileSystemResource(dir + "index.html");   // app routes like /prep or /admin/feedback
                    }
                });
    }
}
