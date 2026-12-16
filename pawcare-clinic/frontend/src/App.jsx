import { useEffect, useState } from "react";

const INITIAL_FORM = {
  petName: "",
  ownerName: "",
  kennelType: "SMALL",
  checkInDate: "2026-12-24",
  nights: "2",
};

const currency = new Intl.NumberFormat("vi-VN", {
  style: "currency",
  currency: "VND",
  maximumFractionDigits: 0,
});

async function request(path, options = {}) {
  const response = await fetch(path, {
    ...options,
    headers: {
      "Content-Type": "application/json",
      ...options.headers,
    },
  });
  const body = await response.text();
  let data = null;
  if (body) {
    try {
      data = JSON.parse(body);
    } catch {
      throw new Error("Backend trả về dữ liệu không hợp lệ.");
    }
  }
  if (!response.ok) {
    throw new Error(data?.error || `Yêu cầu thất bại (${response.status}).`);
  }
  return data;
}

function messageOf(error) {
  return error instanceof Error ? error.message : "Đã xảy ra lỗi không xác định.";
}

export default function App() {
  const [today, setToday] = useState("...");
  const [stays, setStays] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [statusFilter, setStatusFilter] = useState("");
  const [petNameFilter, setPetNameFilter] = useState("");
  const [reportDate, setReportDate] = useState("2026-12-26");
  const [report, setReport] = useState(null);
  const [rescheduleDates, setRescheduleDates] = useState({});
  const [loyaltyCodes, setLoyaltyCodes] = useState({});
  const [historyByStay, setHistoryByStay] = useState({});
  const [historyErrors, setHistoryErrors] = useState({});
  const [expandedHistory, setExpandedHistory] = useState(null);
  const [banner, setBanner] = useState(null);
  const [busy, setBusy] = useState(false);

  async function loadStays(filters = {}) {
    const params = new URLSearchParams();
    if (filters.petName?.trim()) params.set("petName", filters.petName.trim());
    if (filters.status) params.set("status", filters.status);
    const query = params.toString();
    const data = await request(`/api/stays${query ? `?${query}` : ""}`);
    setStays(data);
  }

  useEffect(() => {
    async function initialize() {
      try {
        const health = await request("/api/health");
        setToday(health.today);
        setForm((current) => ({ ...current, checkInDate: health.today }));
        await loadStays();
      } catch (error) {
        setBanner({ type: "err", text: messageOf(error) });
      }
    }
    initialize();
  }, []);

  async function runAction(action, successText) {
    setBusy(true);
    setBanner(null);
    try {
      await action();
      if (successText) setBanner({ type: "ok", text: successText });
    } catch (error) {
      setBanner({ type: "err", text: messageOf(error) });
    } finally {
      setBusy(false);
    }
  }

  function submitCreate(event) {
    event.preventDefault();
    runAction(async () => {
      await request("/api/stays", {
        method: "POST",
        body: JSON.stringify({ ...form, nights: Number(form.nights) }),
      });
      setForm({ ...INITIAL_FORM, checkInDate: today });
      await loadStays({ petName: petNameFilter, status: statusFilter });
    }, "Đã tạo đơn lưu trú.");
  }

  function submitFilter(event) {
    event.preventDefault();
    runAction(() => loadStays({ petName: petNameFilter, status: statusFilter }));
  }

  function cancelStay(stayId) {
    if (!window.confirm(`Bạn có chắc muốn huỷ đơn #${stayId}?`)) return;
    runAction(async () => {
      await request(`/api/stays/${stayId}/cancel`, { method: "POST" });
      await loadStays({ petName: petNameFilter, status: statusFilter });
    }, `Đã huỷ đơn #${stayId}.`);
  }

  function rescheduleStay(stayId) {
    runAction(async () => {
      const result = await request(`/api/stays/${stayId}/reschedule`, {
        method: "POST",
        body: JSON.stringify({ newDate: rescheduleDates[stayId] || "" }),
      });
      setHistoryByStay((current) => ({ ...current, [stayId]: result.history }));
      await loadStays({ petName: petNameFilter, status: statusFilter });
    }, `Đã đổi lịch đơn #${stayId}.`);
  }

  function toggleHistory(stayId) {
    if (expandedHistory === stayId) {
      setExpandedHistory(null);
      return;
    }
    setExpandedHistory(stayId);
    if (historyByStay[stayId]) return;
    setHistoryErrors((current) => ({ ...current, [stayId]: "" }));
    runAction(async () => {
      try {
        const history = await request(`/api/stays/${stayId}/reschedules`);
        setHistoryByStay((current) => ({ ...current, [stayId]: history }));
      } catch (error) {
        setHistoryErrors((current) => ({ ...current, [stayId]: messageOf(error) }));
        throw error;
      }
    });
  }

  function completeStay(stayId) {
    runAction(async () => {
      await request(`/api/stays/${stayId}/complete`, {
        method: "POST",
        body: JSON.stringify({ loyaltyCode: loyaltyCodes[stayId] || "" }),
      });
      await loadStays({ petName: petNameFilter, status: statusFilter });
    }, `Đã hoàn tất đơn #${stayId}.`);
  }

  function loadReport(event) {
    event.preventDefault();
    runAction(async () => {
      const params = new URLSearchParams({ date: reportDate });
      setReport(await request(`/api/reports/daily?${params}`));
    });
  }

  return (
    <main>
      <header className="page-header">
        <div>
          <p className="eyebrow">PAWCARE CLINIC</p>
          <h1>Quản lý lịch lưu trú thú cưng</h1>
          <p className="meta">Ngày hệ thống (TODAY): <strong>{today}</strong></p>
        </div>
      </header>

      {banner && (
        <div className={`banner ${banner.type}`} role="status">
          <span>{banner.text}</span>
          <button type="button" className="dismiss" aria-label="Đóng thông báo" onClick={() => setBanner(null)}>×</button>
        </div>
      )}

      <section className="card">
        <div className="section-heading">
          <div>
            <p className="eyebrow">ĐẶT CHỖ</p>
            <h2>Tạo đơn lưu trú mới</h2>
          </div>
        </div>
        <form className="form-grid" onSubmit={submitCreate}>
          <label>
            Tên thú cưng
            <input
              value={form.petName}
              onChange={(event) => setForm({ ...form, petName: event.target.value })}
              maxLength="100"
              required
            />
          </label>
          <label>
            Tên chủ nuôi
            <input
              value={form.ownerName}
              onChange={(event) => setForm({ ...form, ownerName: event.target.value })}
              maxLength="100"
              required
            />
          </label>
          <label>
            Loại chuồng
            <select
              value={form.kennelType}
              onChange={(event) => setForm({ ...form, kennelType: event.target.value })}
            >
              <option value="SMALL">SMALL — 200.000 đ/đêm</option>
              <option value="LARGE">LARGE — 250.000 đ/đêm</option>
            </select>
          </label>
          <label>
            Ngày nhận chuồng
            <input
              type="date"
              value={form.checkInDate}
              onChange={(event) => setForm({ ...form, checkInDate: event.target.value })}
              required
            />
          </label>
          <label>
            Số đêm (1–30)
            <input
              type="number"
              min="1"
              max="30"
              value={form.nights}
              onChange={(event) => setForm({ ...form, nights: event.target.value })}
              required
            />
          </label>
          <div className="form-action">
            <button type="submit" disabled={busy}>Đặt lịch</button>
          </div>
        </form>
      </section>

      <section className="card">
        <div className="section-heading">
          <div>
            <p className="eyebrow">DANH SÁCH</p>
            <h2>Đơn lưu trú</h2>
          </div>
          <span className="count">{stays.length} đơn</span>
        </div>
        <form className="filter-row" onSubmit={submitFilter}>
          <label className="search-field">
            Tìm thú cưng
            <input
              placeholder="Ví dụ: Milo"
              value={petNameFilter}
              onChange={(event) => setPetNameFilter(event.target.value)}
            />
          </label>
          <label>
            Trạng thái
            <select value={statusFilter} onChange={(event) => setStatusFilter(event.target.value)}>
              <option value="">Tất cả trạng thái</option>
              <option value="BOOKED">BOOKED</option>
              <option value="CANCELLED">CANCELLED</option>
              <option value="COMPLETED">COMPLETED</option>
            </select>
          </label>
          <button type="submit" className="secondary" disabled={busy}>Lọc đơn</button>
        </form>

        <div className="table-scroll">
          <table>
            <thead>
              <tr>
                <th>ID</th>
                <th>Thú cưng / Chủ nuôi</th>
                <th>Chuồng</th>
                <th>Ngày nhận</th>
                <th>Đêm</th>
                <th>Giá gốc</th>
                <th>Phí đổi</th>
                <th>Lần đổi</th>
                <th>Trạng thái</th>
                <th>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {stays.length === 0 ? (
                <tr><td className="empty" colSpan="10">Không tìm thấy đơn lưu trú.</td></tr>
              ) : stays.map((stay) => (
                <FragmentRow
                  key={stay.id}
                  stay={stay}
                  busy={busy}
                  expanded={expandedHistory === stay.id}
                  history={historyByStay[stay.id]}
                  historyError={historyErrors[stay.id]}
                  rescheduleDate={rescheduleDates[stay.id] || ""}
                  loyaltyCode={loyaltyCodes[stay.id] || ""}
                  onRescheduleDate={(value) => setRescheduleDates((current) => ({ ...current, [stay.id]: value }))}
                  onLoyaltyCode={(value) => setLoyaltyCodes((current) => ({ ...current, [stay.id]: value }))}
                  onCancel={() => cancelStay(stay.id)}
                  onReschedule={() => rescheduleStay(stay.id)}
                  onComplete={() => completeStay(stay.id)}
                  onToggleHistory={() => toggleHistory(stay.id)}
                />
              ))}
            </tbody>
          </table>
        </div>
      </section>

      <section className="card">
        <div className="section-heading">
          <div>
            <p className="eyebrow">THỐNG KÊ</p>
            <h2>Công suất và doanh thu theo ngày</h2>
          </div>
        </div>
        <form className="filter-row report-form" onSubmit={loadReport}>
          <label>
            Ngày báo cáo
            <input type="date" value={reportDate} onChange={(event) => setReportDate(event.target.value)} required />
          </label>
          <button type="submit" disabled={busy}>Xem báo cáo</button>
        </form>
        {report && (
          <div className="report-results">
            <h3>Kết quả ngày {report.date}</h3>
            <div className="report-grid">
              <ReportCard title="Chuồng SMALL" value={`${report.smallUsed}/4`} detail={`Còn ${report.smallRemaining} chỗ`} />
              <ReportCard title="Chuồng LARGE" value={`${report.largeUsed}/4`} detail={`Còn ${report.largeRemaining} chỗ`} />
              <ReportCard title="Đơn hoàn tất" value={report.completedCount} detail="Đơn có ngày nhận trùng ngày báo cáo" />
              <ReportCard title="Doanh thu gốc" value={currency.format(report.totalPrice)} />
              <ReportCard title="Phí đổi lịch" value={currency.format(report.totalFee)} />
              <ReportCard title="Giảm giá" value={currency.format(report.totalDiscount)} />
              <ReportCard title="Thực thu" value={currency.format(report.totalFinalAmount)} featured />
            </div>
          </div>
        )}
      </section>
    </main>
  );
}

function FragmentRow({
  stay,
  busy,
  expanded,
  history,
  historyError,
  rescheduleDate,
  loyaltyCode,
  onRescheduleDate,
  onLoyaltyCode,
  onCancel,
  onReschedule,
  onComplete,
  onToggleHistory,
}) {
  return (
    <>
      <tr>
        <td>#{stay.id}</td>
        <td><strong>{stay.petName}</strong><span className="subtext">{stay.ownerName}</span></td>
        <td>{stay.kennelType}</td>
        <td>{stay.checkInDate}</td>
        <td>{stay.nights}</td>
        <td>{currency.format(stay.totalPrice)}</td>
        <td>{currency.format(stay.totalFee || 0)}</td>
        <td>{stay.rescheduleCount || 0}/2</td>
        <td><span className={`status status-${stay.status.toLowerCase()}`}>{stay.status}</span></td>
        <td>
          <div className="actions">
            {stay.status === "BOOKED" && (
              <>
                <div className="inline-action">
                  <input
                    aria-label={`Ngày đổi lịch đơn ${stay.id}`}
                    type="date"
                    value={rescheduleDate}
                    onChange={(event) => onRescheduleDate(event.target.value)}
                  />
                  <button type="button" className="secondary" onClick={onReschedule} disabled={busy || !rescheduleDate}>Đổi</button>
                </div>
                <div className="inline-action">
                  <input
                    aria-label={`Mã ưu đãi đơn ${stay.id}`}
                    placeholder="PAW10 (tuỳ chọn)"
                    value={loyaltyCode}
                    onChange={(event) => onLoyaltyCode(event.target.value)}
                  />
                  <button type="button" onClick={onComplete} disabled={busy}>Hoàn tất</button>
                </div>
                <button type="button" className="danger" onClick={onCancel} disabled={busy}>Huỷ đơn</button>
              </>
            )}
            <button type="button" className="link-button" onClick={onToggleHistory} disabled={busy}>
              {expanded ? "Ẩn lịch sử" : "Lịch sử đổi"}
            </button>
            {stay.finalAmount != null && <span className="final-amount">Thực thu: {currency.format(stay.finalAmount)}</span>}
          </div>
        </td>
      </tr>
      {expanded && (
        <tr className="history-row">
          <td colSpan="10">
            <strong>Lịch sử đổi lịch — đơn #{stay.id}</strong>
            {historyError ? <p>Không tải được lịch sử: {historyError}</p> : !history ? <p>Đang tải lịch sử...</p> : history.length === 0 ? <p>Chưa có lần đổi lịch nào.</p> : (
              <div className="table-scroll">
                <table className="history-table">
                  <thead>
                    <tr><th>Ngày cũ</th><th>Ngày mới</th><th>Báo trước</th><th>Phí</th><th>Ngày thực hiện</th></tr>
                  </thead>
                  <tbody>
                    {history.map((item) => (
                      <tr key={item.id}>
                        <td>{item.oldCheckInDate}</td>
                        <td>{item.newCheckInDate}</td>
                        <td>{item.daysBefore} ngày</td>
                        <td>{currency.format(item.fee)}</td>
                        <td>{item.createdDate}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </td>
        </tr>
      )}
    </>
  );
}

function ReportCard({ title, value, detail, featured = false }) {
  return (
    <div className={`report-card${featured ? " featured" : ""}`}>
      <span>{title}</span>
      <strong>{value}</strong>
      {detail && <small>{detail}</small>}
    </div>
  );
}
