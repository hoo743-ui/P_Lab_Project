package com.plab.backend.equipment;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EquipmentRepository extends JpaRepository<Equipment, Long> {

    default Page<Equipment> findByKeyword(String keyword, Pageable pageable) {
        String term = keyword == null ? "" : keyword.strip();
        if (term.isEmpty()) {
            return findAll(pageable);
        }
        return findByCodeContainingIgnoreCaseOrNameContainingIgnoreCase(term, term, pageable);
    }

    Page<Equipment> findByCodeContainingIgnoreCaseOrNameContainingIgnoreCase(
            String code, String name, Pageable pageable);
}
