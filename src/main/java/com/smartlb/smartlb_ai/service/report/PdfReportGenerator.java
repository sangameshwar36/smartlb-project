package com.smartlb.smartlb_ai.service.report;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Pure Java, zero-dependency PDF 1.4 document generator.
 * Produces clean, standards-compliant PDF reports without external libraries.
 */
public class PdfReportGenerator {

    public static byte[] generatePdf(
        String title,
        Long tenantId,
        Instant start,
        Instant end,
        double dataCompletenessPct,
        List<String> headers,
        List<List<String>> rows
    ) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            List<Long> offsets = new ArrayList<>();

            // 1. Header
            write(out, "%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n");

            // Build page stream content
            ByteArrayOutputStream streamOut = new ByteArrayOutputStream();
            StringBuilder s = new StringBuilder();

            // Header Banner
            s.append("BT\n");
            s.append("/F2 18 Tf\n");
            s.append("50 740 Td\n");
            s.append("(").append(escapePdf(title)).append(") Tj\n");

            s.append("/F1 10 Tf\n");
            s.append("0 -20 Td\n");
            s.append("(SmartLB-AI Enterprise Load Balancer Platform) Tj\n");

            s.append("/F1 9 Tf\n");
            s.append("0 -15 Td\n");
            s.append("(Tenant ID: ").append(tenantId)
             .append("   |   Period: ").append(escapePdf(start.toString())).append(" to ").append(escapePdf(end.toString()))
             .append("   |   Data Completeness: ").append(dataCompletenessPct).append("%) Tj\n");

            s.append("0 -12 Td\n");
            s.append("(Generated at: ").append(escapePdf(Instant.now().toString())).append(") Tj\n");

            // Horizontal line
            s.append("ET\n");
            s.append("0.5 w\n");
            s.append("50 680 m 562 680 l S\n");

            // Table headers
            s.append("BT\n");
            s.append("/F2 9 Tf\n");
            s.append("50 660 Td\n");
            StringBuilder headerLine = new StringBuilder();
            for (String h : headers) {
                headerLine.append(padRight(h, 22));
            }
            s.append("(").append(escapePdf(headerLine.toString())).append(") Tj\n");

            // Table rows (max 35 rows per page for single-page layout)
            s.append("/F1 8 Tf\n");
            int maxRows = Math.min(rows.size(), 35);
            for (int i = 0; i < maxRows; i++) {
                List<String> row = rows.get(i);
                StringBuilder rowLine = new StringBuilder();
                for (String cell : row) {
                    rowLine.append(padRight(cell != null ? cell : "", 22));
                }
                s.append("0 -14 Td\n");
                s.append("(").append(escapePdf(rowLine.toString())).append(") Tj\n");
            }

            if (rows.size() > maxRows) {
                s.append("0 -16 Td\n");
                s.append("/F1 8 Tf\n");
                s.append("(Showing top ").append(maxRows).append(" of ").append(rows.size()).append(" rows) Tj\n");
            }

            // Footer
            s.append("0 -30 Td\n");
            s.append("/F1 8 Tf\n");
            s.append("(SmartLB-AI Distributed Observability & SLA Engine \u2014 Confidential) Tj\n");
            s.append("ET\n");

            byte[] streamBytes = s.toString().getBytes(StandardCharsets.ISO_8859_1);

            // Object 1: Catalog
            offsets.add((long) out.size());
            write(out, "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");

            // Object 2: Pages
            offsets.add((long) out.size());
            write(out, "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n");

            // Object 3: Page
            offsets.add((long) out.size());
            write(out, "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Contents 4 0 R " +
                "/Resources << /Font << /F1 5 0 R /F2 6 0 R >> >> >>\nendobj\n");

            // Object 4: Content stream
            offsets.add((long) out.size());
            write(out, "4 0 obj\n<< /Length " + streamBytes.length + " >>\nstream\n");
            out.write(streamBytes);
            write(out, "\nendstream\nendobj\n");

            // Object 5: Font F1
            offsets.add((long) out.size());
            write(out, "5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n");

            // Object 6: Font F2 (Bold)
            offsets.add((long) out.size());
            write(out, "6 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>\nendobj\n");

            // Xref Table
            long startXref = out.size();
            write(out, "xref\n0 7\n0000000000 65535 f \n");
            for (Long offset : offsets) {
                write(out, String.format("%010d 00000 n \n", offset));
            }

            // Trailer
            write(out, "trailer\n<< /Size 7 /Root 1 0 R >>\n");
            write(out, "startxref\n" + startXref + "\n%%EOF\n");

            return out.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("Failed to generate PDF document", e);
        }
    }

    private static void write(ByteArrayOutputStream out, String str) throws IOException {
        out.write(str.getBytes(StandardCharsets.ISO_8859_1));
    }

    private static String escapePdf(String text) {
        if (text == null) return "";
        return text.replace("\\", "\\\\")
            .replace("(", "\\(")
            .replace(")", "\\)")
            .replace("\r", " ")
            .replace("\n", " ");
    }

    private static String padRight(String s, int n) {
        if (s == null) s = "";
        if (s.length() > n - 1) {
            return s.substring(0, n - 2) + " ";
        }
        return String.format("%-" + n + "s", s);
    }
}

