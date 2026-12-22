package com.yourapp.expenseinvoice.reporting;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Function;

/** Minimal RFC 4180 writer. Text cells that a spreadsheet would run as a formula get a leading apostrophe. */
final class Csv {

    private Csv() {}

    static <T> String write(List<String> header, List<T> rows, Function<T, List<Object>> cells) {
        StringBuilder out = new StringBuilder(String.join(",", header)).append("\r\n");
        for (T row : rows) {
            out.append(String.join(",", cells.apply(row).stream().map(Csv::cell).toList())).append("\r\n");
        }
        return out.toString();
    }

    static String cell(Object value) {
        if (value == null) return "";
        if (value instanceof BigDecimal d) return d.toPlainString();
        String s = value.toString();
        if (value instanceof String && !s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) {
            s = "'" + s;
        }
        boolean quote = s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r");
        return quote ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }
}
