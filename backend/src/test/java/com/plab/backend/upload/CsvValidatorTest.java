
package com.plab.backend.upload;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CsvValidatorTest {

    private final CsvValidator validator = new CsvValidator();

    private static final String HEADER =
        "timestamp,TP2,TP3,H1,DV_pressure,Reservoirs,"
            + "Oil_temperature,Motor_current\n";

    @Test
    void validCsv() {
        String csv = HEADER
            + "2020-02-01 00:00:00,1,2,3,4,5,6,7\n"
            + "2020-02-01 00:00:10,1,2,3,4,5,6,7\n";

        var result = validate(csv);

        assertTrue(result.valid());
        assertEquals(2, result.rowCount());
        assertEquals(7, result.measurementColumnCount());
        assertTrue(result.errors().isEmpty());
    }

    @Test
    void missingColumns() {
        String csv = "timestamp,TP2\n"
            + "2020-02-01 00:00:00,1\n";

        var result = validate(csv);

        assertFalse(result.valid());
        assertTrue(result.errors().contains("missing_columns"));
    }

    @Test
    void invalidInterval() {
        String csv = HEADER
            + "2020-02-01 00:00:00,1,2,3,4,5,6,7\n"
            + "2020-02-01 00:01:00,1,2,3,4,5,6,7\n";

        var result = validate(csv);

        assertFalse(result.valid());
        assertTrue(result.errors().contains("invalid_interval"));
    }

    @Test
    void duplicateTimestamp() {
        String csv = HEADER
            + "2020-02-01 00:00:00,1,2,3,4,5,6,7\n"
            + "2020-02-01 00:00:00,1,2,3,4,5,6,7\n";

        var result = validate(csv);

        assertFalse(result.valid());
        assertTrue(result.errors().contains("invalid_interval"));
    }

    @Test
    void invalidTimestamp() {
        String csv = HEADER
            + "invalid,1,2,3,4,5,6,7\n";

        var result = validate(csv);

        assertFalse(result.valid());
        assertTrue(result.errors().contains("invalid_timestamp"));
    }

    @Test
    void emptyFile() {
        var result = validator.validate(new byte[0]);

        assertFalse(result.valid());
        assertTrue(result.errors().contains("empty_body"));
    }

    @Test
    void invalidColumnCount() {
        String csv = HEADER
            + "2020-02-01 00:00:00,1,2,3\n";

        var result = validate(csv);

        assertFalse(result.valid());
        assertTrue(result.errors().contains("invalid_csv"));
    }

    @Test
    void utf8Bom() {
        String csv = "\uFEFF" + HEADER
            + "2020-02-01 00:00:00,1,2,3,4,5,6,7\n"
            + "2020-02-01 00:00:10,1,2,3,4,5,6,7\n";

        assertTrue(validate(csv).valid());
    }

    private CsvValidator.ValidationResult validate(String csv) {
        return validator.validate(
            csv.getBytes(StandardCharsets.UTF_8)
        );
    }
}
