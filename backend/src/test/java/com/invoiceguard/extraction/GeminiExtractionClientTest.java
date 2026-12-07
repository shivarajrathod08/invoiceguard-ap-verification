package com.invoiceguard.extraction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.invoiceguard.config.InvoiceGuardProperties;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class GeminiExtractionClientTest {

    @Autowired
    private InvoiceGuardProperties springProperties;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void defaultConfigurationUsesGemini35FlashLite() {
        InvoiceGuardProperties defaults = new InvoiceGuardProperties();
        assertThat(defaults.getGemini().getModel()).isEqualTo("gemini-3.5-flash-lite");
        assertThat(springProperties.getGemini().getModel()).isEqualTo("gemini-3.5-flash-lite");
    }

    @Test
    void callsGenerateContentWithGemini35FlashLiteAndParsesStructuredResponse() throws Exception {
        AtomicReference<String> capturedPath = new AtomicReference<>();
        AtomicReference<String> capturedApiKeyHeader = new AtomicReference<>();
        AtomicReference<String> capturedQuery = new AtomicReference<>();
        AtomicReference<JsonNode> capturedBody = new AtomicReference<>();

        String geminiResponseJson = """
                {
                  "candidates": [
                    {
                      "content": {
                        "parts": [
                          {
                            "thought": true,
                            "text": "Extracting invoice fields from PDF."
                          },
                          {
                            "text": "{\\"vendorName\\":\\"CivicTech Infrastructure Ltd.\\",\\"vendorAddress\\":\\"450 Municipal Way\\",\\"vendorTaxId\\":\\"849201442RT0001\\",\\"invoiceNumber\\":\\"0042-INV\\",\\"invoiceDate\\":\\"2026-03-10\\",\\"dueDate\\":\\"2026-04-09\\",\\"currency\\":\\"CAD\\",\\"purchaseOrderNumber\\":\\"PO-2026-8812\\",\\"subtotal\\":13500.00,\\"taxRate\\":10.0,\\"taxAmount\\":1350.00,\\"discountAmount\\":null,\\"grandTotal\\":14850.00,\\"lineItems\\":[{\\"description\\":\\"Telemetry Nodes\\",\\"quantity\\":20,\\"unitPrice\\":450.00,\\"taxRate\\":10.0,\\"taxAmount\\":900.00,\\"lineTotal\\":9000.00}],\\"extractionNotes\\":null,\\"evidenceSnippets\\":[\\"0042-INV\\"]}"
                          }
                        ]
                      }
                    }
                  ]
                }
                """;

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            capturedPath.set(exchange.getRequestURI().getPath());
            capturedQuery.set(exchange.getRequestURI().getRawQuery());
            capturedApiKeyHeader.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
            byte[] reqBytes = exchange.getRequestBody().readAllBytes();
            capturedBody.set(objectMapper.readTree(reqBytes));

            byte[] respBytes = geminiResponseJson.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, respBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(respBytes);
            }
        });
        server.start();

        InvoiceGuardProperties props = new InvoiceGuardProperties();
        props.getGemini().setApiKey("test-server-key");
        props.getGemini().setModel("gemini-3.5-flash-lite");
        props.getGemini().setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1beta");

        GeminiExtractionClient client = new GeminiExtractionClient(
                props,
                new ExtractionResultParser(objectMapper),
                objectMapper
        );

        ExtractionResultParser.ParsedExtraction result = client.extractInvoice(
                "%PDF-1.4 sample".getBytes(StandardCharsets.UTF_8),
                "application/pdf"
        );

        assertThat(capturedPath.get()).isEqualTo("/v1beta/models/gemini-3.5-flash-lite:generateContent");
        assertThat(capturedQuery.get()).isNull();
        assertThat(capturedApiKeyHeader.get()).isEqualTo("test-server-key");

        JsonNode reqBody = capturedBody.get();
        assertThat(reqBody.path("generationConfig").has("temperature")).isFalse();
        assertThat(reqBody.path("generationConfig").path("thinkingConfig").path("thinkingLevel").asText())
                .isEqualTo("MINIMAL");
        assertThat(reqBody.path("generationConfig").path("responseMimeType").asText())
                .isEqualTo("application/json");
        assertThat(reqBody.path("generationConfig").path("responseSchema").path("properties").has("invoiceNumber"))
                .isTrue();
        assertThat(reqBody.path("contents").get(0).path("parts").get(0).path("inlineData").path("mimeType").asText())
                .isEqualTo("application/pdf");

        assertThat(result.data().vendorName()).isEqualTo("CivicTech Infrastructure Ltd.");
        assertThat(result.data().invoiceNumber()).isEqualTo("0042-INV");
        assertThat(result.data().discountAmount()).isNull();
        assertThat(result.data().grandTotal()).isEqualByComparingTo(new BigDecimal("14850.00"));
        assertThat(result.data().lineItems()).hasSize(1);
    }

    @Test
    void normalizesLeadingModelsPrefixAndSurfacesHttp404Message() throws IOException {
        AtomicReference<String> capturedPath = new AtomicReference<>();

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            capturedPath.set(exchange.getRequestURI().getPath());
            byte[] errBytes = "{\"error\":{\"message\":\"Model not found\"}}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(404, errBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(errBytes);
            }
        });
        server.start();

        InvoiceGuardProperties props = new InvoiceGuardProperties();
        props.getGemini().setApiKey("test-server-key");
        props.getGemini().setModel("models/gemini-3.5-flash-lite");
        props.getGemini().setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1beta");

        GeminiExtractionClient client = new GeminiExtractionClient(
                props,
                new ExtractionResultParser(objectMapper),
                objectMapper
        );

        assertThatThrownBy(() -> client.extractInvoice(new byte[]{1, 2, 3}, "image/png"))
                .isInstanceOf(GeminiExtractionClient.GeminiExtractionException.class)
                .hasMessageContaining("HTTP 404")
                .hasMessageContaining("Model not found");

        assertThat(capturedPath.get()).isEqualTo("/v1beta/models/gemini-3.5-flash-lite:generateContent");
    }

    @Test
    void failsCleanlyWhenApiKeyMissing() {
        InvoiceGuardProperties props = new InvoiceGuardProperties();
        props.getGemini().setApiKey("");
        GeminiExtractionClient client = new GeminiExtractionClient(
                props,
                new ExtractionResultParser(objectMapper),
                objectMapper
        );

        assertThatThrownBy(() -> client.extractInvoice(new byte[]{1, 2, 3}, "application/pdf"))
                .isInstanceOf(GeminiExtractionClient.GeminiExtractionException.class)
                .hasMessageContaining("GEMINI_API_KEY missing");
    }
}
