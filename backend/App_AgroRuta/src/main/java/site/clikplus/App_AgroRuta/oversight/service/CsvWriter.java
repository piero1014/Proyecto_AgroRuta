package site.clikplus.App_AgroRuta.oversight.service;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;

/**
 * CSV RFC 4180 en UTF-8 con BOM (para que las hojas de calculo reconozcan tildes y ñ). Separador coma, fin de
 * linea CRLF, comillas dobles cuando el valor contiene coma, comillas o saltos de linea. Valores nulos = celda
 * vacia. Instantes en ISO-8601 con el desfase de Lima. Para evitar la inyeccion de formulas, un texto que empieza
 * con = + - @ o tabulador se antepone con un apostrofo.
 */
public final class CsvWriter implements AutoCloseable {

    private static final DateTimeFormatter ISO = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(OversightSql.LIMA);

    private final Writer out;
    private long rows;

    public CsvWriter(OutputStream stream) throws IOException {
        this.out = new OutputStreamWriter(stream, StandardCharsets.UTF_8);
        out.write('﻿');
    }

    public CsvWriter header(String... columns) throws IOException {
        line((Object[]) columns);
        rows = 0;
        return this;
    }

    public void line(Object... values) throws IOException {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                out.write(',');
            }
            out.write(cell(values[i]));
        }
        out.write("\r\n");
        rows++;
    }

    public long rows() {
        return rows;
    }

    static String cell(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof BigDecimal d) {
            return d.stripTrailingZeros().toPlainString();
        }
        if (value instanceof Number || value instanceof Boolean) {
            return value.toString();
        }
        if (value instanceof Instant t) {
            return ISO.format(t);
        }
        if (value instanceof LocalDate d) {
            return d.toString();
        }
        String s = value instanceof Collection<?> c ? String.join("; ", c.stream().map(String::valueOf).toList())
                : value.toString();
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0) {
            s = "'" + s;
        }
        if (s.contains(",") || s.contains("\"") || s.contains("\n") || s.contains("\r")) {
            s = "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    public static List<String> list(List<String> values) {
        return values == null ? List.of() : values;
    }

    @Override
    public void close() throws IOException {
        out.flush();
    }
}
