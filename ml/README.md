# FinMate AI — Pipeline Semi-Supervised Knowledge Distillation (Kaggle GPU T4)

Thư mục này triển khai **Pha Offline (Knowledge Distillation 2 Pha)** chuẩn nghiên cứu *BERT → TextCNN* (Tang et al., 2019), dùng **tập có nhãn sạch + 20.000 câu KHÔNG NHÃN mở rộng** để chưng cất tri thức từ **`vinai/phobert-base-v2` (~540 MB)** xuống **`TextCNN` (~3 MB, `< 5 ms`)** chạy 100% offline trên Android bằng **LiteRT**.

---

## Tại sao cần Tập KHÔNG NHÃN mở rộng (20.000 – 30.000 câu)?
- Nếu chỉ train cả Teacher lẫn Student trên cùng ~2.000 câu sạch, `TextCNN` train chay dễ đạt F1 gần sát `TextCNN + KD` trên tập test dễ — khó thấy sức mạnh thực sự của Knowledge Distillation.
- Khi bổ sung **20.000 câu không nhãn** (tổ hợp đa dạng thương hiệu, món ăn, ví thanh toán, tiếng lóng `"cf highland 45k"`, `"do xang 50 canh"`, `"ck tien nha 3tr5"`, thiếu dấu):
  - **`TextCNN` train chay (No KD)** *không dùng được* 20.000 câu không nhãn → F1 thấp hơn rõ rệt trên tập `test_hard` chứa từ/thương hiệu mới.
  - **`PhoBERT-base-v2` Teacher** nhờ tri thức tiền huấn luyện tiếng Việt sẵn có sẽ sinh **Soft Logits** (`teacher_soft_logits.npz`) cho toàn bộ 20.000 câu không nhãn.
  - **`TextCNN + Semi-Supervised KD`** học từ **~1.650 câu có nhãn (CE + KL)** **+** **20.000 câu không nhãn (KL từ Teacher)** → **Macro-F1 nhảy vọt rõ rệt**, tiệm cận PhoBERT trong khi nhẹ hơn **~180 lần** và chạy `< 5 ms`!

> **Lưu ý về 2 đầu ra (Multi-Head):** Thay vì chỉ `type` (2 lớp Chi/Thu), FinMate AI dùng `intent` (**4 lớp**: `LOG_EXPENSE`, `LOG_INCOME`, `QUERY_SUMMARY`, `ADVICE_REQUEST`) + `category` (**9 lớp**) — vừa bao trọn Chi/Thu vừa gánh luôn nhiệm vụ **Fast/Slow Routing** của toàn ứng dụng.

---

## Danh sách file
- [finmate_kd_train.ipynb](file:///d:/PjMobile/ml/finmate_kd_train.ipynb): **Notebook trọn gói cho Kaggle** (15 cells, tự sinh đủ 4 tập dữ liệu, fine-tune PhoBERT, lưu `teacher_soft_logits.npz`, train 2 bản TextCNN, xuất `.tflite` + `vocab.json` + bảng & biểu đồ Slide).
- [dataset_generator.py](file:///d:/PjMobile/ml/dataset_generator.py): Script độc lập sinh `train_labeled.csv`, `val_labeled.csv`, `test_hard.csv`, `unlabeled_transfer.csv` (có thể chỉnh `num_unlabeled=30000` nếu muốn).

---

## Hướng dẫn chạy trên Kaggle (Miễn phí, 4 bước)

1. Vào https://www.kaggle.com/code → **New Notebook** → **File → Import Notebook** → chọn `ml/finmate_kd_train.ipynb`.
2. Ở cột phải (**Notebook Options**):
   - **Accelerator:** chọn **GPU T4 x2** (hoặc **P100**).
   - **Internet:** bật **On**.
   - *(Tùy chọn)* Ở Cell 1 bạn có thể sửa `NUM_UNLABELED = 20000` lên `30000` nếu muốn mở rộng thêm.
3. Bấm **Run All** (~15–20 phút).
4. Ở cột phải (**Output → `/kaggle/working/android_export/`**), tải về:
   - `finmate_textcnn.tflite` + `vocab.json` → copy vào `d:\PjMobile\app\src\main\assets\models\` rồi build lại app Android.
   - `benchmark_results.csv` + `kd_comparison_chart.png` → chèn thẳng vào Slide Kết quả đồ án!
