package com.pawcare.service;

import com.pawcare.dto.CompleteStayRequest;
import com.pawcare.dto.CreateStayRequest;
import com.pawcare.dto.DailyReportResponse;
import com.pawcare.dto.RescheduleLogResponse;
import com.pawcare.dto.RescheduleRequest;
import com.pawcare.dto.RescheduleResponse;
import com.pawcare.dto.StayResponse;
import com.pawcare.entity.KennelType;
import com.pawcare.entity.RescheduleLog;
import com.pawcare.entity.Stay;
import com.pawcare.entity.StayStatus;
import com.pawcare.exception.ApiException;
import com.pawcare.repository.RescheduleLogRepository;
import com.pawcare.repository.StayRepository;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StayService {

  public static final int MAX_CAPACITY_PER_TYPE = 4;
  public static final int MAX_RESCHEDULES = 2;
  public static final int PAW10_MIN_NIGHTS = 2;
  public static final int PAW10_MAX_DISCOUNT = 100_000;

  private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;

  private final StayRepository stayRepository;
  private final RescheduleLogRepository rescheduleLogRepository;
  private final LocalDate today;

  public StayService(StayRepository stayRepository, RescheduleLogRepository rescheduleLogRepository,
      @Value("${pawcare.today:2026-12-20}") String todayRaw) {
    this.stayRepository = stayRepository;
    this.rescheduleLogRepository = rescheduleLogRepository;
    this.today = LocalDate.parse(todayRaw.trim(), DATE_FORMAT);
  }

  @Transactional(readOnly = true)
  public List<StayResponse> listStays(String petName, String statusRaw) {
    StayStatus status = null;
    if (statusRaw != null && !statusRaw.isBlank()) {
      status = parseStatusFilter(statusRaw);
    }
    String term = petName == null ? "" : petName.trim();

    List<Stay> stays;
    if (status == null && term.isEmpty()) {
      stays = stayRepository.findAllByOrderByIdAsc();
    } else if (status == null) {
      stays = stayRepository.findByPetNameContainingIgnoreCaseOrderByIdAsc(term);
    } else if (term.isEmpty()) {
      stays = stayRepository.findByStatusOrderByIdAsc(status);
    } else {
      stays = stayRepository.findByStatusAndPetNameContainingIgnoreCaseOrderByIdAsc(status, term);
    }
    return stays.stream().map(StayService::toResponse).toList();
  }

  @Transactional
  public StayResponse createStay(CreateStayRequest request) {
    if (request == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Request body is required");
    }
    String petName = requireText(request.petName(), "petName");
    String ownerName = requireText(request.ownerName(), "ownerName");
    if (petName.length() > 100 || ownerName.length() > 100) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "petName and ownerName must be at most 100 characters");
    }
    KennelType kennelType = parseKennelType(request.kennelType());
    LocalDate checkInDate = parseDate(request.checkInDate(), "checkInDate");
    if (checkInDate.isBefore(today)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "checkInDate must not be before today");
    }
    Integer nights = request.nights();
    if (nights == null || nights < 1 || nights > 30) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "nights must be an integer between 1 and 30");
    }
    long used = stayRepository.countByCheckInDateAndStatusAndKennelType(
        checkInDate, StayStatus.BOOKED, kennelType);
    if (used >= MAX_CAPACITY_PER_TYPE) {
      throw new ApiException(HttpStatus.CONFLICT, "No capacity left for " + kennelType + " on " + checkInDate);
    }

    Stay stay = new Stay();
    stay.setPetName(petName);
    stay.setOwnerName(ownerName);
    stay.setKennelType(kennelType);
    stay.setCheckInDate(checkInDate);
    stay.setNights(nights);
    stay.setTotalPrice(kennelType.getPricePerNight() * nights);
    stay.setStatus(StayStatus.BOOKED);
    stay.setRescheduleCount(0);
    stay.setTotalFee(0);
    stay.setDiscount(0);
    stay.setFinalAmount(null);
    return toResponse(stayRepository.save(stay));
  }

  @Transactional
  public StayResponse cancelStay(Long stayId) {
    Stay stay = findStay(stayId);
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be cancelled");
    }
    stay.setStatus(StayStatus.CANCELLED);
    return toResponse(stayRepository.save(stay));
  }

  @Transactional
  public RescheduleResponse rescheduleStay(Long stayId, RescheduleRequest request) {
    Stay stay = findStay(stayId);
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be rescheduled");
    }
    if (request == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Request body is required");
    }
    LocalDate newDate = parseDate(request.newDate(), "newDate");
    if (newDate.equals(stay.getCheckInDate())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate must differ from current checkInDate");
    }
    if (newDate.isBefore(today)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate must not be before today");
    }
    if (stay.getRescheduleCount() >= MAX_RESCHEDULES) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum reschedule limit reached");
    }
    LocalDate oldDate = stay.getCheckInDate();
    if (oldDate.isBefore(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Stay check-in date is already in the past");
    }
    long used = stayRepository.countByCheckInDateAndStatusAndKennelType(
        newDate, StayStatus.BOOKED, stay.getKennelType());
    if (used >= MAX_CAPACITY_PER_TYPE) {
      throw new ApiException(HttpStatus.CONFLICT,
          "No capacity left for " + stay.getKennelType() + " on " + newDate);
    }

    long daysBefore = ChronoUnit.DAYS.between(today, oldDate);
    int fee;
    if (daysBefore >= 3) {
      fee = 0;
    } else if (daysBefore >= 1) {
      fee = (int) Math.round(stay.getTotalPrice() * 0.15);
    } else {
      fee = (int) Math.round(stay.getTotalPrice() * 0.30);
    }

    stay.setCheckInDate(newDate);
    stay.setRescheduleCount(stay.getRescheduleCount() + 1);
    stay.setTotalFee(stay.getTotalFee() + fee);
    stayRepository.save(stay);

    RescheduleLog log = new RescheduleLog(stay, oldDate, newDate, (int) daysBefore, fee, today);
    rescheduleLogRepository.save(log);

    List<RescheduleLogResponse> history = rescheduleLogRepository.findByStayIdOrderByIdAsc(stayId).stream()
        .map(StayService::toLogResponse)
        .toList();
    return new RescheduleResponse(toResponse(stay), fee, history);
  }

  @Transactional(readOnly = true)
  public List<RescheduleLogResponse> getRescheduleHistory(Long stayId) {
    findStay(stayId);
    return rescheduleLogRepository.findByStayIdOrderByIdAsc(stayId).stream()
        .map(StayService::toLogResponse)
        .toList();
  }

  @Transactional
  public StayResponse completeStay(Long stayId, CompleteStayRequest request) {
    Stay stay = findStay(stayId);
    if (stay.getStatus() != StayStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED stays can be completed");
    }
    String loyaltyCode = request == null || request.loyaltyCode() == null
        ? "" : request.loyaltyCode().trim();
    int discount = 0;
    if (!loyaltyCode.isEmpty()) {
      if (!"PAW10".equals(loyaltyCode)) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid loyalty code");
      }
      if (stay.getNights() < PAW10_MIN_NIGHTS) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "PAW10 requires at least 2 nights");
      }
      discount = (int) Math.min(Math.round(stay.getTotalPrice() * 0.10), PAW10_MAX_DISCOUNT);
    }
    stay.setDiscount(discount);
    stay.setFinalAmount(stay.getTotalPrice() + stay.getTotalFee() - discount);
    stay.setStatus(StayStatus.COMPLETED);
    return toResponse(stayRepository.save(stay));
  }

  @Transactional(readOnly = true)
  public DailyReportResponse dailyReport(String rawDate) {
    if (rawDate == null || rawDate.isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "date is required");
    }
    LocalDate date = parseDate(rawDate, "date");
    int smallUsed = (int) stayRepository.countByCheckInDateAndStatusAndKennelType(
        date, StayStatus.BOOKED, KennelType.SMALL);
    int largeUsed = (int) stayRepository.countByCheckInDateAndStatusAndKennelType(
        date, StayStatus.BOOKED, KennelType.LARGE);
    List<Stay> completed = stayRepository.findByCheckInDateAndStatus(date, StayStatus.COMPLETED);
    long totalPrice = 0;
    long totalFee = 0;
    long totalDiscount = 0;
    long totalFinalAmount = 0;
    for (Stay stay : completed) {
      totalPrice += stay.getTotalPrice();
      totalFee += stay.getTotalFee();
      totalDiscount += stay.getDiscount();
      totalFinalAmount += stay.getFinalAmount() == null ? 0 : stay.getFinalAmount();
    }
    return new DailyReportResponse(
        date.toString(),
        smallUsed,
        Math.max(0, MAX_CAPACITY_PER_TYPE - smallUsed),
        largeUsed,
        Math.max(0, MAX_CAPACITY_PER_TYPE - largeUsed),
        completed.size(),
        totalPrice,
        totalFee,
        totalDiscount,
        totalFinalAmount);
  }

  private Stay findStay(Long stayId) {
    return stayRepository.findById(stayId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Stay not found"));
  }

  private static String requireText(String raw, String field) {
    if (raw == null || raw.trim().isEmpty()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, field + " must not be blank");
    }
    return raw.trim();
  }

  private static KennelType parseKennelType(String raw) {
    if (raw == null || raw.isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "kennelType must be SMALL or LARGE");
    }
    try {
      return KennelType.valueOf(raw.trim());
    } catch (IllegalArgumentException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "kennelType must be SMALL or LARGE");
    }
  }

  private static StayStatus parseStatusFilter(String raw) {
    try {
      return StayStatus.valueOf(raw.trim());
    } catch (IllegalArgumentException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "status must be BOOKED, CANCELLED or COMPLETED");
    }
  }

  private static LocalDate parseDate(String raw, String field) {
    if (raw == null || raw.isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, field + " is required");
    }
    try {
      return LocalDate.parse(raw.trim(), DATE_FORMAT);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, field + " must be a valid date in YYYY-MM-DD format");
    }
  }

  private static StayResponse toResponse(Stay stay) {
    return new StayResponse(
        stay.getId(),
        stay.getPetName(),
        stay.getOwnerName(),
        stay.getKennelType().name(),
        stay.getCheckInDate().toString(),
        stay.getNights(),
        stay.getTotalPrice(),
        stay.getStatus().name(),
        stay.getRescheduleCount(),
        stay.getTotalFee(),
        stay.getDiscount(),
        stay.getFinalAmount());
  }

  private static RescheduleLogResponse toLogResponse(RescheduleLog log) {
    return new RescheduleLogResponse(
        log.getId(),
        log.getStay().getId(),
        log.getOldCheckInDate().toString(),
        log.getNewCheckInDate().toString(),
        log.getDaysBefore(),
        log.getFee(),
        log.getCreatedDate().toString());
  }
}
