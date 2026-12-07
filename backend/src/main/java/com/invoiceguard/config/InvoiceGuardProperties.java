package com.invoiceguard.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "invoiceguard")
public class InvoiceGuardProperties {

    private String appVersion = "1.0.0";
    private String environment = "development";
    private int maxUploadMb = 15;
    private List<String> corsAllowedOrigins = List.of("http://localhost:5173", "http://localhost:8080");
    private boolean devFailureSimulatorEnabled = false;
    private GeminiProperties gemini = new GeminiProperties();

    public String getAppVersion() {
        return appVersion;
    }

    public void setAppVersion(String appVersion) {
        this.appVersion = appVersion;
    }

    public String getEnvironment() {
        return environment;
    }

    public void setEnvironment(String environment) {
        this.environment = environment;
    }

    public int getMaxUploadMb() {
        return maxUploadMb;
    }

    public void setMaxUploadMb(int maxUploadMb) {
        this.maxUploadMb = maxUploadMb;
    }

    public List<String> getCorsAllowedOrigins() {
        return corsAllowedOrigins;
    }

    public void setCorsAllowedOrigins(List<String> corsAllowedOrigins) {
        this.corsAllowedOrigins = corsAllowedOrigins;
    }

    public boolean isDevFailureSimulatorEnabled() {
        return devFailureSimulatorEnabled;
    }

    public void setDevFailureSimulatorEnabled(boolean devFailureSimulatorEnabled) {
        this.devFailureSimulatorEnabled = devFailureSimulatorEnabled;
    }

    public GeminiProperties getGemini() {
        return gemini;
    }

    public void setGemini(GeminiProperties gemini) {
        this.gemini = gemini;
    }

    public boolean isGeminiConfigured() {
        return gemini != null && gemini.getApiKey() != null && !gemini.getApiKey().isBlank();
    }

    public boolean isProductionEnvironment() {
        return "production".equalsIgnoreCase(environment) || "prod".equalsIgnoreCase(environment);
    }

    public static class GeminiProperties {
        private String apiKey = "";
        private String model = "gemini-3.5-flash-lite";
        private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";
        private int timeoutSeconds = 45;

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public int getTimeoutSeconds() {
            return timeoutSeconds;
        }

        public void setTimeoutSeconds(int timeoutSeconds) {
            this.timeoutSeconds = timeoutSeconds;
        }
    }
}
