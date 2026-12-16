package com.pawcare.dto;

public record RescheduleLogResponse(
    Long id,
    Long stayId,
    String oldCheckInDate,
    String newCheckInDate,
    Integer daysBefore,
    Integer fee,
    String createdDate) {
}
