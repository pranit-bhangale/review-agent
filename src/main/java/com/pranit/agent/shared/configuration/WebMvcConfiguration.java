package com.pranit.agent.shared.configuration;

import com.pranit.agent.shared.properties.CorsProperties;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.NullMarked;
import com.pranit.agent.shared.exception.BadRequestException;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.accept.ApiVersionParser;
import org.springframework.web.servlet.config.annotation.ApiVersionConfigurer;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfiguration implements WebMvcConfigurer {

    private final CorsProperties properties;

    @Override
    public void configureApiVersioning(ApiVersionConfigurer configurer) {
        configurer
                .useRequestHeader("X-API-Version")
                .setVersionParser(new VersionParser())
                .addSupportedVersions("v1")
                .setDefaultVersion("v1")
                .detectSupportedVersions(false);
    }

    @Override
    public void addCorsMappings(@NonNull CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(properties.allowedOrigins().toArray(String[]::new))
                .allowedMethods(properties.allowedMethods().toArray(String[]::new))
                .allowedHeaders(properties.allowedHeaders().toArray(String[]::new))
                .allowCredentials(properties.allowCredentials())
                .maxAge(properties.maxAge());
    }

    @NullMarked
    private static final class VersionParser implements ApiVersionParser<Integer> {

        @Override
        public Integer parseVersion(String version) {
            if (!version.matches("v\\d+")) {
                throw new BadRequestException("Invalid API version: " + version);
            }
            return Integer.parseInt(version.substring(1));
        }
    }
}
