package psgtech.cse.linkedindataextractor.api.validation;

/**
 * Neutralizes spreadsheet formula-injection prefixes on CSV export.
 */
public final class CsvSanitizer {

    private CsvSanitizer() {
    }

    public static String sanitizeCell(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        char first = value.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            return "'" + value;
        }
        return value;
    }
}
