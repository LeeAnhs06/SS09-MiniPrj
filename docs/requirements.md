# PawCare requirements and edge cases

## Scope

Deliver the stay-management workflows in the existing Spring Boot, MySQL, and React application. Use the fixed system date from `PAWCARE_TODAY` (default `2026-12-20`). Capacity is four BOOKED stays per check-in date and kennel type. SMALL costs 200,000 VND per night; LARGE costs 250,000 VND per night.

Authentication, online payments, notifications, and check-out date calculations are outside this assignment.

## Stay management

- List stays in ascending ID order; combine optional case-insensitive partial pet-name matching (trim outer whitespace) with optional BOOKED, CANCELLED, or COMPLETED status.
- Reject an unsupported status, blank names, invalid kennel type, invalid calendar date, check-in before TODAY, and nights outside the integer range 1–30 with HTTP 400.
- Create a BOOKED stay with `totalPrice = pricePerNight * nights`; reject a fifth BOOKED stay for the same date and kennel type with HTTP 409.
- Cancellation changes BOOKED to CANCELLED without deleting the row. A missing ID is 404; a CANCELLED or COMPLETED stay is 409.

## Rescheduling

- Only BOOKED stays can be rescheduled. Missing IDs return 404; other statuses, a third reschedule, past original check-in, or full destination capacity return 409.
- Reject an invalid date, a date before TODAY, or the unchanged check-in date with HTTP 400.
- Compute notice from TODAY to the original check-in: 0% for at least 3 days, 15% for 1–2 days, and 30% for the same day. Round each fee to an integer VND amount.
- Persist every change with old and new date, notice days, fee, and execution date; return the updated stay, this operation's fee, and ordered history.

## Completion and daily report

- Only BOOKED stays can complete. No loyalty code means zero discount; `PAW10` requires at least two nights and discounts 10% of the original price, capped at 100,000 VND. Invalid codes and ineligible stays return 400.
- Persist `discount`, `finalAmount = totalPrice + totalFee - discount`, and COMPLETED status. Completed stays cannot be cancelled or rescheduled.
- A daily report requires a valid `YYYY-MM-DD` date. Return BOOKED occupancy and remaining capacity by kennel type, plus completed count and totals for original price, reschedule fees, discounts, and final amount for COMPLETED stays checked in on that date.

## Verification cases

Use the seeded database and fixed TODAY to check, at minimum:

- Search for `" milo "` finds Milo; invalid status returns 400.
- Create a valid stay and verify calculated price; invalid dates/night counts return 400; full per-type capacity returns 409.
- Cancel a BOOKED stay, then verify the row remains and a repeated cancellation returns 409.
- Reschedule with 0%, 15%, and 30% notice; verify destination capacity is per kennel type, the third change is rejected, and history survives reload.
- Complete stay #2 using PAW10; reject an invalid code and PAW10 for a one-night stay; reject cancel/reschedule after completion.
- Check reports for `2026-12-29` and `2026-12-26`, including occupancy and all monetary totals.
