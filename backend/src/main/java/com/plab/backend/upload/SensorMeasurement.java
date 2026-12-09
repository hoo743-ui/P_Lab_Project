
package com.plab.backend.upload;

import com.plab.backend.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.Getter;

@Getter
@Entity
@Table(
    name = "sensor_measurements",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uq_measurements_file_sensor_time",
            columnNames = {
                "file_id",
                "sensor_name",
                "measured_at"
            }
        )
    }
)
public class SensorMeasurement extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "measurement_id")
    private Long id;

    @Column(name = "file_id", nullable = false)
    private Long fileId;

    @Column(name = "equipment_id", nullable = false)
    private Long equipmentId;

    @Column(name = "sensor_name", nullable = false, length = 100)
    private String sensorName;

    @Column(name = "measured_at", nullable = false)
    private LocalDateTime measuredAt;

    @Column(name = "sensor_value")
    private Double sensorValue;

    protected SensorMeasurement() {
    }

    private SensorMeasurement(
        Long fileId,
        Long equipmentId,
        String sensorName,
        LocalDateTime measuredAt,
        Double sensorValue
    ) {
        this.fileId = fileId;
        this.equipmentId = equipmentId;
        this.sensorName = sensorName;
        this.measuredAt = measuredAt;
        this.sensorValue = sensorValue;
    }

    public static SensorMeasurement create(
        Long fileId,
        Long equipmentId,
        String sensorName,
        LocalDateTime measuredAt,
        Double sensorValue
    ) {
        return new SensorMeasurement(
            fileId,
            equipmentId,
            sensorName,
            measuredAt,
            sensorValue
        );
    }
}
