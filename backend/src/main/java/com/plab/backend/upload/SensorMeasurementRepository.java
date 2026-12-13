
package com.plab.backend.upload;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SensorMeasurementRepository
    extends JpaRepository<SensorMeasurement, Long> {

    List<SensorMeasurement> findAllByFileIdAndSensorNameOrderByMeasuredAtAsc(
        Long fileId, String sensorName
    );

    long countByFileId(Long fileId);

    void deleteAllByFileId(Long fileId);
}
