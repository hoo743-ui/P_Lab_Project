
package com.plab.backend.upload;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Component;

@Component
public class CsvValidator {

    public static final long MAX_FILE_SIZE = 20L * 1024 * 1024;

    private static final double MIN_INTERVAL_SEC = 8.0;
    private static final double MAX_INTERVAL_SEC = 12.0;

    public static final List<String> REQUIRED_SENSORS = List.of(
        "TP2",
        "TP3",
        "H1",
        "DV_pressure",
        "Reservoirs",
        "Oil_temperature",
        "Motor_current"
    );

    public ValidationResult validate(byte[] content) {

        if (content == null || content.length == 0) {
            return invalid("empty_body");
        }

        if (content.length > MAX_FILE_SIZE) {
            return invalid("file_too_large");
        }

        String text;

        try {
            text = StandardCharsets.UTF_8.newDecoder()
                .decode(ByteBuffer.wrap(content))
                .toString();
        } catch (CharacterCodingException e) {
            return invalid("invalid_encoding");
        }

        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }

        try {
            return validateRecords(parseCsv(text));
        } catch (DateTimeException e) {
            return invalid("invalid_timestamp");
        } catch (IllegalArgumentException e) {
            return invalid("invalid_csv");
        }
    }

    private ValidationResult validateRecords(
        List<List<String>> records
    ) {

        if (records.isEmpty()) {
            return invalid("missing_columns");
        }

        List<String> headers = records.get(0).stream()
            .map(String::trim)
            .toList();

        Set<String> uniqueHeaders = new HashSet<>(headers);

        int timestampIndex = headers.indexOf("timestamp");

        int sensorCount = (int) REQUIRED_SENSORS.stream()
            .filter(uniqueHeaders::contains)
            .count();

        if (timestampIndex < 0
            || sensorCount != REQUIRED_SENSORS.size()) {

            return new ValidationResult(
                false, null, sensorCount,
                null, null,
                List.of("missing_columns")
            );
        }

        if (uniqueHeaders.size() != headers.size()
            || uniqueHeaders.contains("")) {
            return invalid("invalid_csv");
        }

        int rowCount = 0;

        LocalDateTime first = null;
        LocalDateTime last = null;

        List<Double> intervals = new ArrayList<>();

        for (int i = 1; i < records.size(); i++) {

            List<String> row = records.get(i);

            if (row.stream().allMatch(String::isBlank)) {
                continue;
            }

            if (row.size() != headers.size()) {
                return invalid("invalid_csv");
            }

            LocalDateTime timestamp =
                parseTimestamp(row.get(timestampIndex));

            if (last != null) {

                if (!timestamp.isAfter(last)) {
                    return invalid("invalid_interval");
                }

                Duration difference =
                    Duration.between(last, timestamp);

                intervals.add(
                    difference.getSeconds()
                        + difference.getNano()
                        / 1_000_000_000.0
                );
            }

            if (first == null) {
                first = timestamp;
            }

            last = timestamp;
            rowCount++;
        }

        if (rowCount < 2) {
            return invalid("empty_body");
        }

        double median = median(intervals);

        if (median < MIN_INTERVAL_SEC
            || median > MAX_INTERVAL_SEC) {

            return new ValidationResult(
                false,
                rowCount,
                sensorCount,
                first,
                last,
                List.of("invalid_interval")
            );
        }

        return new ValidationResult(
            true,
            rowCount,
            sensorCount,
            first,
            last,
            List.of()
        );
    }

    public List<List<String>> parseCsv(String text) {

        List<List<String>> records = new ArrayList<>();

        List<String> row = new ArrayList<>();

        StringBuilder field = new StringBuilder();

        boolean inQuotes = false;
        boolean quoteClosed = false;

        for (int i = 0; i < text.length(); i++) {

            char ch = text.charAt(i);

            if (inQuotes) {

                if (ch == '"') {

                    if (i + 1 < text.length()
                        && text.charAt(i + 1) == '"') {

                        field.append('"');
                        i++;

                    } else {
                        inQuotes = false;
                        quoteClosed = true;
                    }

                } else {
                    field.append(ch);
                }

                continue;
            }

            if (quoteClosed
                && ch != ','
                && ch != '\r'
                && ch != '\n') {

                throw new IllegalArgumentException(
                    "Unexpected character after quote"
                );
            }

            if (ch == '"') {

                if (field.length() != 0) {
                    throw new IllegalArgumentException(
                        "Invalid quote"
                    );
                }

                inQuotes = true;

            } else if (ch == ',') {

                row.add(field.toString());
                field.setLength(0);
                quoteClosed = false;

            } else if (ch == '\r' || ch == '\n') {

                if (ch == '\r'
                    && i + 1 < text.length()
                    && text.charAt(i + 1) == '\n') {
                    i++;
                }

                row.add(field.toString());
                field.setLength(0);

                records.add(row);
                row = new ArrayList<>();

                quoteClosed = false;

            } else {

                field.append(ch);
            }
        }

        if (inQuotes) {
            throw new IllegalArgumentException(
                "Unclosed quoted field"
            );
        }

        if (field.length() > 0
            || !row.isEmpty()
            || quoteClosed) {

            row.add(field.toString());
            records.add(row);
        }

        return records;
    }

    public LocalDateTime parseTimestamp(String value) {

        String normalized = value.trim().replace(' ', 'T');

        try {
            return OffsetDateTime.parse(normalized)
                .withOffsetSameInstant(ZoneOffset.UTC)
                .toLocalDateTime();

        } catch (DateTimeParseException e) {

            return LocalDateTime.parse(normalized);
        }
    }

    private double median(List<Double> values) {

        Collections.sort(values);

        int size = values.size();
        int middle = size / 2;

        if (size % 2 == 0) {
            return (values.get(middle - 1)
                + values.get(middle)) / 2.0;
        }

        return values.get(middle);
    }

    private ValidationResult invalid(String errorCode) {

        return new ValidationResult(
            false,
            null,
            null,
            null,
            null,
            List.of(errorCode)
        );
    }

    public record ValidationResult(
        boolean valid,
        Integer rowCount,
        Integer measurementColumnCount,
        LocalDateTime startTimestamp,
        LocalDateTime endTimestamp,
        List<String> errors
    ) {
    }
}
