package com.invoiceguard.configuration;

import com.invoiceguard.config.InvoiceGuardProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@Tag(name = "System", description = "Health check and non-secret system configuration endpoints")
public class SystemController {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectProvider<Flyway> flywayProvider;
    private final InvoiceGuardProperties properties;

    public SystemController(JdbcTemplate jdbcTemplate,
                            ObjectProvider<Flyway> flywayProvider,
                            InvoiceGuardProperties properties) {
        this.jdbcTemplate = jdbcTemplate;
        this.flywayProvider = flywayProvider;
        this.properties = properties;
    }

    public record HealthResponse(
            String status,
            String database,
            String flywayVersion,
            boolean geminiConfigured,
            String environment,
            Instant timestamp
    ) {}

    public record SystemInfoResponse(
            String applicationName,
            String version,
            String environment,
            boolean geminiConfigured,
            String geminiModel,
            boolean structuredJsonSchemaEnabled,
            boolean untrustedInputIsolationEnabled,
            String databaseStatus,
            String flywayMigrationVersion,
            String storageMode,
            String storageNotice,
            List<String> supportedFormats,
            int maxUploadMb,
            String monetaryPrecisionPolicy,
            String duplicateDetectionPolicy,
            String guardrailNotice
    ) {}

    @GetMapping("/health")
    @Operation(summary = "Check API, PostgreSQL database, Flyway, and Gemini configuration status")
    public ResponseEntity<HealthResponse> health() {
        boolean dbUp = checkDatabase();
        String flywayVersion = resolveFlywayVersion();
        HttpStatus code = dbUp ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(code).body(new HealthResponse(
                dbUp ? "UP" : "DEGRADED",
                dbUp ? "CONNECTED" : "DISCONNECTED",
                flywayVersion,
                properties.isGeminiConfigured(),
                properties.getEnvironment(),
                Instant.now()
        ));
    }

    @GetMapping("/system/info")
    @Operation(summary = "Get non-secret runtime configuration, supported document formats, and policy details")
    public SystemInfoResponse systemInfo() {
        boolean dbUp = checkDatabase();
        return new SystemInfoResponse(
                "InvoiceGuard",
                properties.getAppVersion(),
                properties.getEnvironment(),
                properties.isGeminiConfigured(),
                properties.getGemini().getModel(),
                true,
                true,
                dbUp ? "Connected (PostgreSQL)" : "Disconnected",
                resolveFlywayVersion(),
                "TEMPORARY_IN_MEMORY",
                "Temporary Processing Mode — Uploaded invoice files are hashed (SHA-256) and processed in memory without persistent object storage. In-memory previews do not survive container restarts.",
                List.of("PDF", "PNG", "JPG", "JPEG"),
                properties.getMaxUploadMb(),
                "Deterministic Java BigDecimal (HALF_UP) with ±0.02 line tolerance and ±0.05 total rounding tolerance.",
                "3-Layer Detection: (1) Exact SHA-256 file hash, (2) Advisory-locked & unique-indexed normalized vendor + invoice #, (3) Potential match by vendor + amount/date.",
                "InvoiceGuard assists verification only and never authorizes or executes payments."
        );
    }

    private boolean checkDatabase() {
        try {
            Integer one = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            return one != null && one == 1;
        } catch (Exception e) {
            return false;
        }
    }

    private String resolveFlywayVersion() {
        try {
            Flyway flyway = flywayProvider.getIfAvailable();
            if (flyway == null) return "unknown";
            MigrationInfo current = flyway.info().current();
            return current != null ? "V" + current.getVersion().getVersion() + " (" + current.getDescription() + ")" : "pending";
        } catch (Exception e) {
            return "unknown";
        }
    }
}
