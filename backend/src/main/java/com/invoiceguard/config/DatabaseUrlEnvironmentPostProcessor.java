package com.invoiceguard.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Normalizes Render-style DATABASE_URL (postgres:// or postgresql://) into Spring Boot JDBC properties
 * when SPRING_DATASOURCE_URL is not explicitly configured.
 */
public class DatabaseUrlEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String explicitJdbc = environment.getProperty("SPRING_DATASOURCE_URL");
        String dbUser = environment.getProperty("DATABASE_USERNAME");
        String dbPass = environment.getProperty("DATABASE_PASSWORD");
        Map<String, Object> fallbackAuth = new HashMap<>();
        if ((environment.getProperty("SPRING_DATASOURCE_USERNAME") == null || environment.getProperty("SPRING_DATASOURCE_USERNAME").isBlank())
                && dbUser != null && !dbUser.isBlank()) {
            fallbackAuth.put("spring.datasource.username", dbUser);
        }
        if ((environment.getProperty("SPRING_DATASOURCE_PASSWORD") == null || environment.getProperty("SPRING_DATASOURCE_PASSWORD").isBlank())
                && dbPass != null && !dbPass.isBlank()) {
            fallbackAuth.put("spring.datasource.password", dbPass);
        }
        if (!fallbackAuth.isEmpty()) {
            environment.getPropertySources().addFirst(new MapPropertySource("databaseFallbackCredentials", fallbackAuth));
        }

        if (explicitJdbc != null && !explicitJdbc.isBlank()) {
            return;
        }
        String databaseUrl = environment.getProperty("DATABASE_URL");
        if (databaseUrl == null || databaseUrl.isBlank()) {
            return;
        }
        if (databaseUrl.startsWith("jdbc:")) {
            Map<String, Object> props = Map.of("spring.datasource.url", databaseUrl);
            environment.getPropertySources().addFirst(new MapPropertySource("renderDatabaseUrl", props));
            return;
        }
        if (databaseUrl.startsWith("postgres://") || databaseUrl.startsWith("postgresql://")) {
            URI uri = URI.create(databaseUrl);
            String host = uri.getHost();
            int port = uri.getPort() > 0 ? uri.getPort() : 5432;
            String path = uri.getPath();
            String query = uri.getQuery();
            String jdbcUrl = "jdbc:postgresql://" + host + ":" + port + path;
            if (query != null && !query.isBlank()) {
                jdbcUrl += "?" + query;
            }
            Map<String, Object> props = new HashMap<>();
            props.put("spring.datasource.url", jdbcUrl);
            if (uri.getUserInfo() != null && !uri.getUserInfo().isBlank()) {
                String[] parts = uri.getUserInfo().split(":", 2);
                props.put("spring.datasource.username", URLDecoder.decode(parts[0], StandardCharsets.UTF_8));
                if (parts.length > 1) {
                    props.put("spring.datasource.password", URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
                }
            }
            environment.getPropertySources().addFirst(new MapPropertySource("renderDatabaseUrl", props));
        }
    }
}
