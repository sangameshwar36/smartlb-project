package com.smartlb.smartlb_ai.service.report;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

/**
 * Pure Java RFC-4180 compliant CSV report formatter.
 */
public class CsvReportGenerator {

    public static byte[] generateCsv(
        String title,
        Long tenantId,
        Instant start,
        Instant end,
        double dataCompletenessPct,
        List<String> headers,
        List<List<String>> rows
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("# Report: ").append(escapeComment(title)).append("\n");
        sb.append("# Tenant ID: ").append(tenantId).append("\n");
        sb.append("# Period: ").append(start).append(" to ").append(end).append("\n");
        sb.append("# Data Completeness: ").append(dataCompletenessPct).append("%\n");
        sb.append("# Generated At: ").append(Instant.now()).append("\n#\n");

        // Headers
        for (int i = 0; i < headers.size(); i++) {
            sb.append(escapeCsvField(headers.get(i)));
            if (i < headers.size() - 1) {
                sb.append(",");
            }
        }
        sb.append("\n");

        // Rows
        for (List<String> row : rows) {
            for (int i = 0; i < row.size(); i++) {
                sb.append(escapeCsvField(row.get(i)));
                if (i < row.size() - 1) {
                    sb.append(",");
                }
            }
            sb.append("\n");
        }

        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String escapeCsvField(String field) {
        if (field == null) {
            return "";
        }
        boolean containsSpecial = field.contains(",") || field.contains("\"") || field.contains("\n") || field.contains("\r");
        if (containsSpecial) {
            return "\"" + field.replace("\"", "\"\"") + "\"";
        }
        return field;
    }

    private static String escapeComment(String text) {
        return text != null ? text.replace("\n", " ").replace("\r", " ") : "";
    }
}

