package com.pawcare.dto;

public record DailyReportResponse(
    String date,
    int smallUsed,
    int smallRemaining,
    int largeUsed,
    int largeRemaining,
    int completedCount,
    long totalPrice,
    long totalFee,
    long totalDiscount,
    long totalFinalAmount) {
}
