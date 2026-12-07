import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Random;

/**
 * Generates deterministic synthetic municipal supplier invoices (PDF and PNG)
 * for InvoiceGuard verification testing. No real personal or financial data.
 */
public class SampleInvoiceGenerator {

    public static void main(String[] args) throws Exception {
        File outDir = args.length > 0 ? new File(args[0]) : new File("samples");
        if (!outDir.exists() && !outDir.mkdirs()) {
            throw new IOException("Cannot create output directory: " + outDir);
        }

        generatePdf(new File(outDir, "test1_clean_invoice.pdf"), new String[]{
                "CIVICTECH INFRASTRUCTURE LTD.",
                "450 Municipal Way, Suite 300, Metro City, ON M5V 2T6",
                "GST/HST Registration: 849201442RT0001",
                "------------------------------------------------------------------------",
                "INVOICE",
                "Invoice Number: INV-2026-0401",
                "Invoice Date:   2026-03-10",
                "Due Date:       2026-04-09",
                "PO Number:      PO-2026-8812",
                "Currency:       CAD",
                "",
                "Bill To: City Council Accounts Payable Dept., 100 City Hall Plaza",
                "------------------------------------------------------------------------",
                "Description                              Qty     Unit Price    Line Total",
                "Smart Streetlight Telemetry Nodes         20        $450.00     $9,000.00",
                "On-Site Calibration & Commissioning       15        $300.00     $4,500.00",
                "------------------------------------------------------------------------",
                "Subtotal:                                                      $13,500.00",
                "Tax (10.0% GST):                                                $1,350.00",
                "Discount:                                                           $0.00",
                "GRAND TOTAL (CAD):                                             $14,850.00"
        });

        generatePoorQualityScanPng(new File(outDir, "test2_poor_quality_scan.png"));

        generatePdf(new File(outDir, "test3_incorrect_grand_total.pdf"), new String[]{
                "HARBOR WASTE MANAGEMENT INC.",
                "88 Dockside Parkway, Metro City, WA 98101",
                "Tax ID: US-91-4420918",
                "------------------------------------------------------------------------",
                "INVOICE",
                "Invoice Number: HWM-2026-119",
                "Invoice Date:   2026-03-14",
                "Due Date:       2026-04-13",
                "PO Number:      PO-2026-3044",
                "Currency:       USD",
                "",
                "Bill To: City Council Public Works & Sanitation",
                "------------------------------------------------------------------------",
                "Description                              Qty     Unit Price    Line Total",
                "Municipal Solid Waste Hauling (Zone A)    10        $350.00     $3,500.00",
                "Hazardous Disposal Surcharge               5        $300.00     $1,500.00",
                "------------------------------------------------------------------------",
                "Subtotal:                                                       $5,000.00",
                "Tax (10.0%):                                                      $500.00",
                "Discount:                                                           $0.00",
                "GRAND TOTAL (USD):                                              $6,150.00"
        });

        generateDuplicateIdentityPng(new File(outDir, "test4_duplicate_identity_scan.png"));

        generatePdf(new File(outDir, "test5_missing_fields.pdf"), new String[]{
                "DOCUMENT STATEMENT / BILLING ADVICE",
                "(Sender header cut off / missing legal vendor name and tax ID)",
                "------------------------------------------------------------------------",
                "Invoice Number: [UNREADABLE]",
                "Date: 2026-03-18",
                "Currency: USD",
                "------------------------------------------------------------------------",
                "Description                              Qty     Unit Price    Line Total",
                "Emergency Water Main Valve Inspection      1        $750.00       $750.00",
                "------------------------------------------------------------------------",
                "GRAND TOTAL (USD):                                                $750.00"
        });

        generatePdf(new File(outDir, "test6_potential_duplicate.pdf"), new String[]{
                "CIVICTECH INFRASTRUCTURE LTD.",
                "450 Municipal Way, Suite 300, Metro City, ON M5V 2T6",
                "GST/HST Registration: 849201442RT0001",
                "------------------------------------------------------------------------",
                "INVOICE",
                "Invoice Number: INV-2026-0499",
                "Invoice Date:   2026-03-10",
                "Due Date:       2026-04-09",
                "PO Number:      PO-2026-8812",
                "Currency:       CAD",
                "",
                "Bill To: City Council Accounts Payable Dept., 100 City Hall Plaza",
                "------------------------------------------------------------------------",
                "Description                              Qty     Unit Price    Line Total",
                "Smart Streetlight Telemetry Nodes (Ph.2)  20        $450.00     $9,000.00",
                "On-Site Calibration & Commissioning       15        $300.00     $4,500.00",
                "------------------------------------------------------------------------",
                "Subtotal:                                                      $13,500.00",
                "Tax (10.0% GST):                                                $1,350.00",
                "Discount:                                                           $0.00",
                "GRAND TOTAL (CAD):                                             $14,850.00"
        });

        System.out.println("Generated 6 synthetic invoices in " + outDir.getAbsolutePath());
    }

    private static void generatePdf(File target, String[] lines) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.LETTER);
            doc.addPage(page);
            PDType1Font monoBold = new PDType1Font(Standard14Fonts.FontName.COURIER_BOLD);
            PDType1Font mono = new PDType1Font(Standard14Fonts.FontName.COURIER);

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float y = 730f;
                for (int i = 0; i < lines.length; i++) {
                    cs.beginText();
                    cs.setFont(i == 0 || lines[i].startsWith("INVOICE") || lines[i].startsWith("GRAND TOTAL") ? monoBold : mono, 10.5f);
                    cs.newLineAtOffset(50f, y);
                    cs.showText(lines[i]);
                    cs.endText();
                    y -= 18f;
                }
            }
            doc.save(target);
        }
    }

    private static void generatePoorQualityScanPng(File target) throws IOException {
        int w = 900;
        int h = 650;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(235, 233, 226));
        g.fillRect(0, 0, w, h);

        // Rotate slightly to simulate crooked flatbed scan
        AffineTransform orig = g.getTransform();
        g.rotate(Math.toRadians(3.2), w / 2.0, h / 2.0);

        g.setColor(new Color(75, 78, 82)); // low-contrast faded toner
        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 20));
        g.drawString("METRO CIVIL WORKS", 70, 90);
        g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 15));
        g.drawString("Invoice #: MCW-7710", 70, 140);
        g.drawString("Date: 2026-03-??  (smudged)", 70, 170);
        g.drawString("Currency: USD", 70, 200);
        g.drawString("--------------------------------------------------", 70, 235);
        g.drawString("Asphalt Patching Crew (40 hrs @ $100)    $4,000.00", 70, 270);
        g.drawString("Traffic Cone Rental                        $200.00", 70, 305);
        g.drawString("--------------------------------------------------", 70, 340);
        g.drawString("Subtotal:                                $4,200.00", 70, 375);
        g.drawString("GRAND TOTAL (USD):                       $4,200.00", 70, 415);

        // Smudge / scanner streak over Tax ID & Date area
        g.setColor(new Color(185, 182, 175, 210));
        g.fillRect(190, 150, 210, 28);
        g.fillRect(65, 102, 260, 18);

        g.setTransform(orig);

        // Add speckle noise
        Random rnd = new Random(42);
        for (int i = 0; i < 4500; i++) {
            int x = rnd.nextInt(w);
            int y = rnd.nextInt(h);
            int v = 130 + rnd.nextInt(90);
            img.setRGB(x, y, new Color(v, v, v).getRGB());
        }
        g.dispose();
        ImageIO.write(img, "png", target);
    }

    private static void generateDuplicateIdentityPng(File target) throws IOException {
        int w = 900;
        int h = 650;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, w, h);
        g.setColor(new Color(15, 23, 42));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 22));
        g.drawString("CivicTech Infrastructure Ltd", 60, 75);
        g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 15));
        g.drawString("GST/HST: 849201442RT0001", 60, 110);
        g.drawString("INVOICE NO: INV 2026/0401", 60, 150);
        g.drawString("DATE: 2026-03-10    DUE: 2026-04-09    CURRENCY: CAD", 60, 180);
        g.drawString("-------------------------------------------------------------", 60, 215);
        g.drawString("Smart Streetlight Telemetry Nodes (20 x $450.00)    $9,000.00", 60, 250);
        g.drawString("On-Site Calibration & Commissioning (15 x $300.00)  $4,500.00", 60, 285);
        g.drawString("-------------------------------------------------------------", 60, 320);
        g.drawString("Subtotal:                                          $13,500.00", 60, 355);
        g.drawString("Tax (10%):                                          $1,350.00", 60, 385);
        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 16));
        g.drawString("GRAND TOTAL (CAD):                                 $14,850.00", 60, 425);
        g.dispose();
        ImageIO.write(img, "png", target);
    }
}
