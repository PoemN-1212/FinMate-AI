# Thuyết minh Chi tiết Phase 4 — Trợ lý Tư vấn Tài chính Offline (Slow Path · Local SLM + On-Device RAG)

> **Tài liệu kỹ thuật nội bộ FinMate AI** · Giải thích chi tiết kiến trúc Phase 4 (`W4-01` → `W4-04`) trước khi triển khai và tham khảo báo cáo/bảo vệ đồ án.

---

## 1. Bức tranh tổng thể: Kiến trúc Edge AI 2 Tốc độ (Fast / Slow Routing)

| Tiêu chí | Fast Path (Phase 2 — `TextCNN .tflite`) | Slow Path (Phase 4 — `Local SLM 4-bit`) |
| :--- | :--- | :--- |
| **Vai trò** | Xử lý ~90% thao tác hằng ngày (ghi thu/chi, hỏi thống kê) | Chỉ kích hoạt khi `intent == ADVICE_REQUEST` hoặc bấm **"AI Tư vấn"** |
| **Kích thước** | ~1.3 MB (đóng gói trong APK) | ~500 MB – 1.0 GB (**đọc từ bộ nhớ ngoài**, không nhét vào APK) |
| **Độ trễ** | `< 5 ms` | ~2 – 6 giây trên CPU/GPU điện thoại |
| **Quyền riêng tư** | **100% Offline** | **100% Offline** (Google MediaPipe `tasks-genai`) |

---

## 2. Sơ đồ luồng On-Device RAG & Fallback

```mermaid
flowchart TD
    Q["Câu hỏi tư vấn ('Tháng này tiêu hoang mục nào? Lập kế hoạch với 800k còn lại')"]
    RAG["BuildRagContextUseCase<br/>Truy vấn Room DB -> JSON sự thật (~300 tokens)"]
    CHECK{"Đã nạp model SLM ngoài<br/>& thiết bị đủ RAM?"}
    SLM["LocalSlmEngine<br/>MediaPipe tasks-genai (0.10.35)<br/>Gemma 3 1B / Qwen2.5-1.5B 4-bit"]
    FB["RuleBasedAdvisorFallback<br/>Phân tích cá nhân hóa từ đúng JSON thật (0% bịa số)"]
    OUT["Hiển thị bong bóng Chat + Badge nguồn suy luận"]

    Q --> RAG --> CHECK
    CHECK -- "Có" --> SLM --> OUT
    CHECK -- "Chưa nạp / RAM yếu" --> FB --> OUT
```

---

## 3. 4 Mảnh ghép kỹ thuật (`W4-01` → `W4-04`)

1. **`W4-01` — `BuildRagContextUseCase`:** Truy vấn Room SQLite tạo `FinancialRagContext` (tổng thu/chi, số dư, tỷ lệ tiết kiệm, điểm sức khỏe, `safeToSpendPerDay`, số tiền người dùng hỏi kèm như `800k`, Top 3 danh mục, vượt/sắp vượt ngân sách, cảnh báo đột biến Z-score, mục tiêu tiết kiệm) → serialize ra JSON gọn + System Prompt chống bịa số.
2. **`W4-02` — `RuleBasedAdvisorFallback`:** Sinh kế hoạch tiết kiệm sát câu hỏi dựa trên chính JSON sự thật khi chưa nạp file SLM hoặc thiết bị RAM yếu (0% crash, 0% ảo giác).
3. **`W4-03` — `LocalSlmEngine` (`com.google.mediapipe:tasks-genai:0.10.35`) & `FinancialAdvisorOrchestrator`:** Lazy init từ file ngoài đã nhập vào `files/slm/`, quản lý giải phóng RAM (`close()`), bắt `OutOfMemoryError` tự rơi về Fallback.
4. **`W4-04` — Giao diện Nạp/Gỡ Model trong `SettingsSection` & Nối Chat:** Cho chọn file `.task` / `.bin` / `.litertlm` qua SAF `OpenDocument`, hiển thị tên & dung lượng file, cho phép gỡ giải phóng bộ nhớ, và nối hoàn chỉnh vào `ProcessChatInputUseCase`.

---

## 4. Phase 4 có cần train trên Kaggle không?
**Không cần train.** Nếu muốn demo Slow Path thật trên điện thoại RAM ≥ 6 GB, chỉ cần tải sẵn file model lượng tử 4-bit định dạng MediaPipe (vd: `gemma3-1b-it-int4.task`) từ HuggingFace/Kaggle Models vào máy rồi chọn trong Cài đặt.
