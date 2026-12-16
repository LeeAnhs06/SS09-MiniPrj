# PawCare coding rules

- Keep Java code compatible with Java 17 and the existing Spring Boot 3 / Gradle structure; keep the frontend compatible with the existing React and Vite setup.
- Use the existing `/api/stays`, `/api/reports/daily`, and `/api/health` endpoints and DTO contracts. Do not duplicate business rules in React.
- Preserve `PAWCARE_TODAY` and its default `2026-12-20`; use it for all date-dependent rules rather than the machine clock.
- Return validation and business-rule errors as HTTP 400, 404, or 409 with a JSON `error` field. Do not turn failed requests into success-shaped UI state.
- Keep stay and reschedule history changes persistent in MySQL; do not delete cancelled rows.
- Preserve the existing seed data and keep capacity checks separated by date, BOOKED status, and kennel type.
- Use meaningful English identifiers and follow the existing Java formatting and React functional-component patterns.
- Keep `.env`, build outputs, Gradle caches, `node_modules`, and frontend `dist` out of Git.
- Verify frontend changes with `npm run build`; verify backend behavior against the documented edge cases in `requirements.md` before recording runtime evidence.
