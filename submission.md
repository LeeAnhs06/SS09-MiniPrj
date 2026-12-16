# PHIẾU NỘP BÀI – HACKATHON 01 (150 PHÚT)

- **Mã đề:** 01
- **Họ và tên:**
- **Lớp:**
- **Link repository GitHub:** Chưa cấu hình remote Git trong bản làm việc này.
- **Hệ điều hành:** Windows
- **Phiên bản Java, Gradle, Node:** Java 17.0.18; Gradle CLI chưa có trong PATH; Node 22.19.0; npm 11.19.0.

---

## 1. Tóm tắt quy trình AI-Driven & Tài liệu trong repository

```text
.github/copilot-instructions.md
docs/requirements.md
docs/implementation-plan.md
```

Đã đọc đề, đối chiếu API/seed data và các ca biên trước khi nối giao diện. Mọi quy tắc giá, sức chứa, ngày TODAY và trạng thái được giữ ở backend; giao diện gọi API và hiển thị lỗi trả về.

---

## 2. Bằng chứng chạy thật – Vấn đề 1

Các request dưới đây đã chạy với API đang phục vụ tại `localhost:8080`; kiểm tra chỉ đọc hoặc yêu cầu bị từ chối, không sửa bộ seed 9 đơn.

```text
GET /api/health
=> 200 {"ok":true,"today":"2026-12-20"}

GET /api/stays
=> 200; 9 đơn (BOOKED=7, CANCELLED=1, COMPLETED=1)

GET /api/stays?petName=%20milo%20
=> 200; tìm thấy 1 đơn, id=1

GET /api/stays?status=INVALID
=> 400 {"error":"status must be BOOKED, CANCELLED or COMPLETED"}

POST /api/stays
{"petName":"Test","ownerName":"Tester","kennelType":"SMALL","checkInDate":"2026-02-31","nights":2}
=> 400 {"error":"checkInDate must be a valid date in YYYY-MM-DD format"}

POST /api/stays
{"petName":"Probe","ownerName":"Probe","kennelType":"SMALL","checkInDate":"2026-12-26","nights":1}
=> 409 {"error":"No capacity left for SMALL on 2026-12-26"}

POST /api/stays/4/cancel
=> 409 {"error":"Only BOOKED stays can be cancelled"}
```

Chưa chạy ca tạo/hủy thành công vì sẽ thay đổi dữ liệu dùng chung; chưa có DB test riêng để khôi phục bộ seed an toàn.

---

## 3. Bằng chứng chạy thật – Vấn đề 2

```text
POST /api/stays/1/reschedule
{"newDate":"2026-12-25"}
=> 400 {"error":"newDate must differ from current checkInDate"}

POST /api/stays/1/reschedule
{"newDate":"2026-12-19"}
=> 400 {"error":"newDate must not be before today"}

GET /api/stays/1/reschedules
=> 200; lịch sử ban đầu rỗng
```

Các ca đổi lịch thành công (phí 0%, 15%, 30%), giới hạn lần thứ 3 và lịch sử sau khi ghi chưa được chạy trên DB seed vì sẽ làm thay đổi trạng thái dữ liệu.

---

## 4. Bằng chứng chạy thật – Vấn đề 3

```text
POST /api/stays/1/complete
{"loyaltyCode":"NOT-A-CODE"}
=> 400 {"error":"Invalid loyalty code"}

POST /api/stays/6/complete
{"loyaltyCode":"PAW10"}
=> 400 {"error":"PAW10 requires at least 2 nights"}

POST /api/stays/5/complete
{"loyaltyCode":""}
=> 409 {"error":"Only BOOKED stays can be completed"}

GET /api/reports/daily?date=2026-02-31
=> 400 {"error":"date must be a valid date in YYYY-MM-DD format"}

GET /api/reports/daily?date=2026-12-26
=> SMALL 4/4 (còn 0), LARGE 0/4 (còn 4), completed=0,
   totalPrice=0, totalFee=0, totalDiscount=0, totalFinalAmount=0

GET /api/reports/daily?date=2026-12-29
=> SMALL 0/4 (còn 4), LARGE 0/4 (còn 4), completed=0,
   totalPrice=0, totalFee=0, totalDiscount=0, totalFinalAmount=0
```

Chưa chạy ca hoàn tất thành công PAW10 trên đơn #2 để tránh ghi thay đổi vào bộ dữ liệu seed.

---

## 5. Phản biện mã agent – Vấn đề 4 (`sample-agent.diff`)

| STT | Vị trí / Đoạn mã lỗi | Hậu quả khi chạy thực tế | Cách sửa đúng |
|---|---|---|---|
| 1 | `cancelStay`: bỏ kiểm tra `stay.getStatus() != BOOKED` | Đơn CANCELLED/COMPLETED vẫn bị trả thành công khi huỷ lại; quy tắc trạng thái bị phá vỡ. | Chỉ cho BOOKED huỷ; trạng thái khác trả 409 và giữ nguyên dòng dữ liệu. |
| 2 | `countByCheckInDateAndStatus(newDate, BOOKED)` | Đếm chung SMALL và LARGE, làm loại chuồng còn chỗ bị từ chối sai hoặc sức chứa từng loại không được đảm bảo. | Đếm theo đủ ngày, BOOKED và `kennelType`; dùng repository method có cả ba điều kiện. |
| 3 | Tính `daysBefore` từ ngày cũ tới ngày mới và trả `new RescheduleResponse(stay, fee, List.of())` | Phí phụ thuộc độ dịch ngày thay vì số ngày báo trước từ TODAY; ngày nhận đã qua không bị chặn đúng. Ngoài ra response dùng entity `Stay` thay cho `StayResponse` và history luôn rỗng, nên không tương thích DTO/không hiển thị lịch sử. | Tính `ChronoUnit.DAYS.between(today, oldDate)`, từ chối oldDate quá khứ; map stay sang `StayResponse` và trả lịch sử từ repository. |

---

## 6. Rà soát thay đổi, Build React & Lịch sử Git

```text
npm run build (pawcare-clinic/frontend)
> vite build
✓ 31 modules transformed
✓ built in 608ms

git log --oneline (trước commit tài liệu bàn giao)
6d578df feat: connect PawCare React workflows
18d57f0 feat: add PawCare stay management backend
114ce2f chore: import starter kit (baseline)

git diff --stat sau commit cuối: không có thay đổi chưa commit
git status --short sau commit cuối: (không có dòng nào)
```

`pawcare-clinic/.env`, `pawcare-clinic/backend/build/`, `pawcare-clinic/backend/.gradle/` và `pawcare-clinic/frontend/node_modules/` đều được ignore, không được đưa vào commit. Không có Git remote trong bản làm việc nên chưa push lên GitHub. Backend chưa được build lại bằng Gradle vì Gradle CLI không có trong PATH; kiểm chứng backend ở trên là các request read-only/validation gửi tới API đang chạy tại máy.
