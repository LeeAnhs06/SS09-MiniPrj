package com.pawcare.dto;

public record StayResponse(
    Long id,
    String petName,
    String ownerName,
    String kennelType,
    String checkInDate,
    Integer nights,
    Integer totalPrice,
    String status,
    Integer rescheduleCount,
    Integer totalFee,
    Integer discount,
    Integer finalAmount) {
}
