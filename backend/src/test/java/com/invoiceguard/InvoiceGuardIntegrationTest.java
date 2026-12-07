package com.invoiceguard;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.invoiceguard.extraction.ExtractionResultParser;
import com.invoiceguard.extraction.GeminiExtractionClient;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class InvoiceGuardIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private GeminiExtractionClient geminiClient;

    private final ExtractionResultParser parser = new ExtractionResultParser(new ObjectMapper());

    @BeforeEach
    void cleanDb() {
        jdbcTemplate.execute("DELETE FROM audit_events");
        jdbcTemplate.execute("DELETE FROM invoice_line_items");
        jdbcTemplate.execute("DELETE FROM invoices");
    }

    @Test
    void endToEndCleanInvoiceUploadValidateAndVerify() throws Exception {
        byte[] pdf = createSyntheticPdf("CivicTech Solutions INV-2026-0001 Total 1100.00");
        when(geminiClient.extractInvoice(any(), anyString())).thenReturn(parser.parse("""
                {
                  "vendorName": "CivicTech Solutions Ltd.",
                  "vendorAddress": "100 Main St, Metro City",
                  "vendorTaxId": "849201442RT0001",
                  "invoiceNumber": "INV-2026-0001",
                  "invoiceDate": "2026-03-01",
                  "dueDate": "2026-03-31",
                  "currency": "CAD",
                  "purchaseOrderNumber": "PO-2026-100",
                  "subtotal": 1000.00,
                  "taxRate": 10.0,
                  "taxAmount": 100.00,
                  "discountAmount": 0.00,
                  "grandTotal": 1100.00,
                  "lineItems": [
                    {"description": "Telemetry Nodes", "quantity": 10, "unitPrice": 100.00, "taxRate": 10.0, "taxAmount": 100.00, "lineTotal": 1000.00}
                  ],
                  "extractionNotes": null,
                  "evidenceSnippets": ["INV-2026-0001"]
                }
                """));

        MockMultipartFile file = new MockMultipartFile("file", "clean.pdf", "application/pdf", pdf);
        MvcResult res = mockMvc.perform(multipart("/api/invoices/upload?sync=true&uploadedBy=M.+Vance")
                        .file(file))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("READY_FOR_REVIEW"))
                .andExpect(jsonPath("$.duplicateStatus").value("NONE"))
                .andExpect(jsonPath("$.validationFailCount").value(0))
                .andReturn();

        String id = objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/invoices/" + id + "/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"VERIFY","reviewerName":"M. Vance","comment":"Verified against PO."}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"));

        mockMvc.perform(get("/api/invoices/" + id + "/audit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].eventType").value("INVOICE_VERIFIED"));
    }

    @Test
    void incorrectTotalAndHumanCorrectionRevalidationFlow() throws Exception {
        byte[] png = createSyntheticPng("Math Mismatch");
        when(geminiClient.extractInvoice(any(), anyString())).thenReturn(parser.parse("""
                {
                  "vendorName": "Harbor Waste Management",
                  "vendorTaxId": "TAX-991",
                  "invoiceNumber": "HWM-2026-09",
                  "invoiceDate": "2026-03-05",
                  "dueDate": "2026-04-04",
                  "currency": "USD",
                  "subtotal": 500.00,
                  "taxAmount": 50.00,
                  "discountAmount": 0.00,
                  "grandTotal": 999.00,
                  "lineItems": [
                    {"description": "Hauling", "quantity": 5, "unitPrice": 100.00, "lineTotal": 500.00}
                  ],
                  "extractionNotes": null,
                  "evidenceSnippets": ["Grand Total: $999.00"]
                }
                """));

        MockMultipartFile file = new MockMultipartFile("file", "mismatch.png", "image/png", png);
        MvcResult uploadRes = mockMvc.perform(multipart("/api/invoices/upload?sync=true").file(file))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$.validationFailCount").value(1))
                .andReturn();

        String id = objectMapper.readTree(uploadRes.getResponse().getContentAsString()).get("id").asText();

        // Clerk corrects grandTotal to 550.00
        mockMvc.perform(put("/api/invoices/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "vendorName": "Harbor Waste Management",
                                  "vendorTaxId": "TAX-991",
                                  "invoiceNumber": "HWM-2026-09",
                                  "invoiceDate": "2026-03-05",
                                  "dueDate": "2026-04-04",
                                  "currency": "USD",
                                  "subtotal": 500.00,
                                  "taxAmount": 50.00,
                                  "discountAmount": 0.00,
                                  "grandTotal": 550.00,
                                  "lineItems": [
                                    {"description": "Hauling", "quantity": 5, "unitPrice": 100.00, "lineTotal": 500.00}
                                  ],
                                  "editedBy": "M. Vance"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY_FOR_REVIEW"))
                .andExpect(jsonPath("$.validationFailCount").value(0));

        mockMvc.perform(get("/api/invoices/" + id + "/audit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.eventType=='FIELD_CORRECTED')]").isNotEmpty());
    }

    @Test
    void concurrentIdenticalUploadsFlagExactDuplicateSafely() throws Exception {
        byte[] pdf = createSyntheticPdf("Duplicate Test Invoice");
        when(geminiClient.extractInvoice(any(), anyString())).thenReturn(parser.parse("""
                {
                  "vendorName": "Apex Office Supplies",
                  "vendorTaxId": "TAX-123",
                  "invoiceNumber": "APX-500",
                  "invoiceDate": "2026-03-01",
                  "dueDate": "2026-03-31",
                  "currency": "USD",
                  "subtotal": 100.00,
                  "taxAmount": 10.00,
                  "grandTotal": 110.00,
                  "lineItems": [{"description": "Paper", "quantity": 10, "unitPrice": 10.00, "lineTotal": 100.00}]
                }
                """));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch startGate = new CountDownLatch(1);
        Callable<String> uploadTask = () -> {
            startGate.await(5, TimeUnit.SECONDS);
            MockMultipartFile f = new MockMultipartFile("file", "dup.pdf", "application/pdf", pdf);
            MvcResult r = mockMvc.perform(multipart("/api/invoices/upload?sync=true").file(f))
                    .andExpect(status().isCreated())
                    .andReturn();
            return objectMapper.readTree(r.getResponse().getContentAsString()).get("duplicateStatus").asText();
        };

        Future<String> f1 = pool.submit(uploadTask);
        Future<String> f2 = pool.submit(uploadTask);
        startGate.countDown();

        List<String> statuses = List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
        pool.shutdown();

        assertThat(statuses).containsExactlyInAnyOrder("NONE", "EXACT_FILE");
    }

    @Test
    void rejectsEncryptedPdfAndUnsupportedFileTypes() throws Exception {
        MockMultipartFile txt = new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes());
        mockMvc.perform(multipart("/api/invoices/upload?sync=true").file(txt))
                .andExpect(status().isBadRequest());

        byte[] encryptedPdf = createEncryptedPdf();
        MockMultipartFile enc = new MockMultipartFile("file", "locked.pdf", "application/pdf", encryptedPdf);
        mockMvc.perform(multipart("/api/invoices/upload?sync=true").file(enc))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Encrypted")));
    }

    @Test
    void extractionFailureTransitionsToFailedAndRecordsAuditEvent() throws Exception {
        byte[] pdf = createSyntheticPdf("Timeout test");
        when(geminiClient.extractInvoice(any(), anyString()))
                .thenThrow(new GeminiExtractionClient.GeminiExtractionException("Gemini API request timed out after 45s."));

        MockMultipartFile file = new MockMultipartFile("file", "timeout.pdf", "application/pdf", pdf);
        MvcResult res = mockMvc.perform(multipart("/api/invoices/upload?sync=true").file(file))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.extractionError").value(org.hamcrest.Matchers.containsString("timed out")))
                .andReturn();

        UUID id = UUID.fromString(objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asText());
        mockMvc.perform(get("/api/invoices/" + id + "/audit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].eventType").value("EXTRACTION_FAILED"));
    }

    @Test
    void manualEditDetectingIdentityDuplicateFlagsWithoutConstraintViolation() throws Exception {
        byte[] pdf1 = createSyntheticPdf("Original PDF");
        byte[] png2 = createSyntheticPng("Reformatted PNG Duplicate");

        when(geminiClient.extractInvoice(any(), anyString())).thenReturn(parser.parse("""
                {
                  "vendorName": "CivicTech Infrastructure Ltd.",
                  "vendorTaxId": "849201442RT0001",
                  "invoiceNumber": "INV-2026-0401",
                  "invoiceDate": "2026-03-10",
                  "dueDate": "2026-04-09",
                  "currency": "CAD",
                  "subtotal": 100.00,
                  "taxAmount": 10.00,
                  "grandTotal": 110.00,
                  "lineItems": [{"description": "Service", "quantity": 1, "unitPrice": 100.00, "lineTotal": 100.00}]
                }
                """));

        mockMvc.perform(multipart("/api/invoices/upload?sync=true")
                        .file(new MockMultipartFile("file", "orig.pdf", "application/pdf", pdf1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.duplicateStatus").value("NONE"));

        when(geminiClient.extractInvoice(any(), anyString())).thenReturn(parser.parse("""
                {
                  "vendorName": "CivicTech Infrastructure Ltd",
                  "vendorTaxId": "849201442RT0001",
                  "invoiceNumber": "INV 2026/0401",
                  "invoiceDate": "2026-03-10",
                  "dueDate": "2026-04-09",
                  "currency": "CAD",
                  "subtotal": 100.00,
                  "taxAmount": 10.00,
                  "grandTotal": 110.00,
                  "lineItems": [{"description": "Service", "quantity": 1, "unitPrice": 100.00, "lineTotal": 100.00}]
                }
                """));

        mockMvc.perform(multipart("/api/invoices/upload?sync=true")
                        .file(new MockMultipartFile("file", "dup.png", "image/png", png2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$.duplicateStatus").value("EXACT_IDENTITY"));
    }

    private byte[] createSyntheticPdf(String text) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 700);
                cs.showText(text);
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private byte[] createEncryptedPdf() throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.addPage(new PDPage());
            AccessPermission ap = new AccessPermission();
            StandardProtectionPolicy spp = new StandardProtectionPolicy("owner123", "user123", ap);
            doc.protect(spp);
            doc.save(out);
            return out.toByteArray();
        }
    }

    private byte[] createSyntheticPng(String text) throws Exception {
        BufferedImage img = new BufferedImage(400, 120, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 400, 120);
        g.setColor(Color.BLACK);
        g.drawString(text, 20, 50);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
