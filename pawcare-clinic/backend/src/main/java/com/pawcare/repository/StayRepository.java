package com.pawcare.repository;

import com.pawcare.entity.KennelType;
import com.pawcare.entity.Stay;
import com.pawcare.entity.StayStatus;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StayRepository extends JpaRepository<Stay, Long> {

  List<Stay> findAllByOrderByIdAsc();

  List<Stay> findByPetNameContainingIgnoreCaseOrderByIdAsc(String petName);

  List<Stay> findByStatusOrderByIdAsc(StayStatus status);

  List<Stay> findByStatusAndPetNameContainingIgnoreCaseOrderByIdAsc(StayStatus status, String petName);

  long countByCheckInDateAndStatusAndKennelType(LocalDate checkInDate, StayStatus status, KennelType kennelType);

  List<Stay> findByCheckInDateAndStatus(LocalDate checkInDate, StayStatus status);
}
