# PHIẾU NỘP BÀI – HACKATHON 01 (150 PHÚT)

- **Mã đề:** 01
- **Họ và tên:** Lê Xuân Ánh
- **Lớp:** CNTT1
- **Link repository GitHub:** https://github.com/LeeAnhs06/SS09-MiniPrj
- **Lưu ý:** Tên repository hiện tại `SS09-MiniPrj` chưa theo cú pháp đề yêu cầu `CNTT1_AIDD_Hackathon01`; người nộp đã chọn giữ repository hiện tại.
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

Các request dưới đây chạy với backend Spring Boot kết nối một MySQL 8 dùng riêng trong Docker. Database thử nghiệm được nạp từ `database/init.sql` (9 đơn ban đầu); không sử dụng hay thay đổi database seed bên ngoài container.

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
{"petName":"VerifiedCreate","ownerName":"Test Owner","kennelType":"SMALL","checkInDate":"2026-12-29","nights":2}
=> 201; id=10, totalPrice=400000, status=BOOKED

POST /api/stays
{"petName":"Test","ownerName":"Tester","kennelType":"SMALL","checkInDate":"2026-02-31","nights":2}
=> 400 {"error":"checkInDate must be a valid date in YYYY-MM-DD format"}

POST /api/stays
{"petName":"BadNights","ownerName":"Tester","kennelType":"SMALL","checkInDate":"2026-12-29","nights":31}
=> 400 {"error":"nights must be an integer between 1 and 30"}

POST /api/stays
{"petName":"Probe","ownerName":"Probe","kennelType":"SMALL","checkInDate":"2026-12-26","nights":1}
=> 409 {"error":"No capacity left for SMALL on 2026-12-26"}

POST /api/stays/10/cancel
=> 200; status=CANCELLED
GET /api/stays?petName=VerifiedCreate
=> 200; đơn id=10 vẫn còn trong MySQL với status=CANCELLED
POST /api/stays/10/cancel
=> 409 {"error":"Only BOOKED stays can be cancelled"}

POST /api/stays (LARGE, 2026-12-26, 1 đêm)
=> 201; totalPrice=250000 dù SMALL cùng ngày đã đủ 4/4 chỗ
POST /api/stays/9999/cancel
=> 404 {"error":"Stay not found"}
```

---

## 3. Bằng chứng chạy thật – Vấn đề 2

```text
POST /api/stays/1/reschedule
{"newDate":"2026-12-27"}
=> 200; fee=0, rescheduleCount=1, history có ngày cũ 2026-12-25

GET /api/stays/1/reschedules (request mới sau khi đổi lịch)
=> 200; lịch sử đã lưu gồm oldCheckInDate=2026-12-25, newCheckInDate=2026-12-27, daysBefore=5, fee=0

POST /api/stays/1/reschedule {"newDate":"2026-12-26"}
=> 409 {"error":"No capacity left for SMALL on 2026-12-26"}
POST /api/stays/1/reschedule {"newDate":"2026-12-28"}
=> 200; fee=0, rescheduleCount=2
POST /api/stays/1/reschedule {"newDate":"2026-12-29"}
=> 409 {"error":"Maximum reschedule limit reached"}

POST /api/stays/2/reschedule {"newDate":"2026-12-30"}
=> 200; báo trước 2 ngày, fee=90000 (15% của 600000)
POST /api/stays/3/reschedule {"newDate":"2026-12-31"}
=> 200; đổi trong ngày, fee=150000 (30% của 500000)
POST /api/stays/1/reschedule {"newDate":"2026-12-28"}
=> 400 {"error":"newDate must differ from current checkInDate"}
POST /api/stays/6/reschedule {"newDate":"2026-12-19"}
=> 400 {"error":"newDate must not be before today"}
```

---

## 4. Bằng chứng chạy thật – Vấn đề 3

```text
POST /api/stays/1/complete
{"loyaltyCode":"NOT-A-CODE"}
=> 400 {"error":"Invalid loyalty code"}

POST /api/stays/6/complete
{"loyaltyCode":"PAW10"}
=> 400 {"error":"PAW10 requires at least 2 nights"}

POST /api/stays/2/complete
{"loyaltyCode":"PAW10"}
=> 200; totalPrice=600000, totalFee=90000, discount=60000, finalAmount=630000

POST /api/stays (SMALL, 2026-12-30, 10 đêm), sau đó POST /api/stays/12/complete {"loyaltyCode":"PAW10"}
=> 201 rồi 200; totalPrice=2000000, discount=100000 (đạt trần), finalAmount=1900000

POST /api/stays/2/cancel và POST /api/stays/2/reschedule {"newDate":"2026-12-29"}
=> cả hai trả 409 vì đơn đã COMPLETED

GET /api/reports/daily?date=2026-02-31
=> 400 {"error":"date must be a valid date in YYYY-MM-DD format"}

GET /api/reports/daily
=> 400 {"error":"date is required"}

GET /api/reports/daily?date=2026-12-26
=> SMALL 4/4 (còn 0), LARGE 1/4 (còn 3), completed=0,
   totalPrice=0, totalFee=0, totalDiscount=0, totalFinalAmount=0

GET /api/reports/daily?date=2026-12-30
=> completed=2, totalPrice=2600000, totalFee=90000,
   totalDiscount=160000, totalFinalAmount=2530000
```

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
✓ built in 717ms

Backend (Docker image gradle:8.14.3-jdk17)
gradle test bootJar --no-daemon
=> BUILD SUCCESSFUL; compileJava và bootJar thành công (project hiện chưa có test source)

API verification
=> Các request thành công/lỗi ở mục 2–4 chạy qua backend trên MySQL 8 tách biệt;
   tất cả assertion về mã HTTP, trạng thái, phí, giảm giá và tổng báo cáo đạt.

Browser
=> Edge headless tải giao diện qua Vite; DOM hiển thị TODAY=2026-12-20,
   12 đơn từ API, gồm Milo và các trạng thái đã cập nhật trên database kiểm thử.

git log --oneline (trước commit bằng chứng cuối)
aa36e1f docs: document PawCare requirements and verification
6d578df feat: connect PawCare React workflows
18d57f0 feat: add PawCare stay management backend
114ce2f chore: import starter kit (baseline)

git diff --stat trước commit: chỉ submission.md thay đổi
git status --short sau commit bằng chứng cuối: sạch
```

`pawcare-clinic/.env`, `pawcare-clinic/backend/build/`, `pawcare-clinic/backend/.gradle/`, `pawcare-clinic/frontend/node_modules/` và `pawcare-clinic/frontend/dist/` không được đưa vào Git. URL GitHub trong phiếu do người nộp cung cấp; bản làm việc này chưa cấu hình remote hoặc push các commit lên GitHub.
