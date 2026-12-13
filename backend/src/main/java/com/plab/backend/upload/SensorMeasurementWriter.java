
package com.plab.backend.upload;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class SensorMeasurementWriter {

    private static final int BATCH_SIZE = 1000;

    private static final String INSERT_SQL = """
            INSERT INTO sensor_measurements
            (file_id, equipment_id, sensor_name,
             measured_at, sensor_value)
            VALUES (?, ?, ?, ?, ?)
            """;

    private final JdbcTemplate jdbcTemplate;
    private final CsvValidator csvValidator;

    public SensorMeasurementWriter(
        JdbcTemplate jdbcTemplate,
        CsvValidator csvValidator
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.csvValidator = csvValidator;
    }

    public void save(
        Long fileId,
        Long equipmentId,
        byte[] content
    ) {

        String text = new String(
            content, StandardCharsets.UTF_8
        );

        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }

        List<List<String>> records =
            csvValidator.parseCsv(text);

        if (records.isEmpty()) {
            return;
        }

        List<String> headers = records.get(0)
            .stream()
            .map(String::trim)
            .toList();

        int timestampIndex =
            headers.indexOf("timestamp");

        List<String> sensors =
            CsvValidator.REQUIRED_SENSORS;

        List<Integer> sensorIndexes = sensors.stream()
            .map(headers::indexOf)
            .toList();

        List<Object[]> batch =
            new ArrayList<>(BATCH_SIZE);

        for (int i = 1; i < records.size(); i++) {

            List<String> row = records.get(i);

            if (row.stream().allMatch(String::isBlank)) {
                continue;
            }

            LocalDateTime measuredAt =
                csvValidator.parseTimestamp(
                    row.get(timestampIndex)
                );

            for (int j = 0; j < sensors.size(); j++) {

                String sensorName = sensors.get(j);

                String rawValue =
                    row.get(sensorIndexes.get(j));

                Double sensorValue =
                    parseSensorValue(rawValue);

                batch.add(new Object[]{
                    fileId,
                    equipmentId,
                    sensorName,
                    Timestamp.valueOf(measuredAt),
                    sensorValue
                });

                if (batch.size() >= BATCH_SIZE) {
                    insertBatch(batch);
                    batch.clear();
                }
            }
        }

        if (!batch.isEmpty()) {
            insertBatch(batch);
        }
    }

    private void insertBatch(List<Object[]> batch) {

        jdbcTemplate.batchUpdate(
            INSERT_SQL,
            batch,
            new int[]{
                Types.BIGINT,
                Types.BIGINT,
                Types.VARCHAR,
                Types.TIMESTAMP,
                Types.DOUBLE
            }
        );
    }

    private Double parseSensorValue(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        try {
            double parsed =
                Double.parseDouble(value.trim());

            return Double.isFinite(parsed)
                ? parsed
                : null;

        } catch (NumberFormatException e) {
            return null;
        }
    }
}
