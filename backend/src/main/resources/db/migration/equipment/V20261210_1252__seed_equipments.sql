-- 1, 2, 3호기 초기 설비 데이터 등록

INSERT INTO equipments (equipment_code, equipment_name)
VALUES
    ('APU-01', '1호기'),
    ('APU-02', '2호기'),
    ('APU-03', '3호기')
ON DUPLICATE KEY UPDATE
    equipment_code = equipments.equipment_code;