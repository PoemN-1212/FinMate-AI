"""
FinMate AI — Semi-Supervised Knowledge Distillation Dataset Generator (v4)
--------------------------------------------------------------------------
Balanced 75% / 25% lexical-split strategy with zero cross-category label collisions:

1. Labeled Clean Set (~3,200 train+val):
   - Balanced across all 4 intents (including boosted LOG_INCOME ~650) and 9 categories.
   - Covers 75% of Vietnamese finance vocabulary + slang/abbreviations ("cf highland",
     "bhx", "50 canh", "ck tien nha", "ting ting", "xanh sm", "gs25", no-diacritic).

2. Hard Generalization Test Set (`test_hard` ~750):
   - Zero normalized overlap with `train_labeled`, `val_labeled`, or `unlabeled_transfer`.
   - 65% strictly held-out unseen brands/items/templates + 35% unseen casual/no-diacritic
     combinations so the benchmark honestly measures real-world generalization without
     ambiguous cross-category contradictions.

3. Large Unlabeled Transfer Set (`unlabeled_transfer` — 20,000 sentences):
   - Balanced combinatorial corpus (NO hard labels); Teacher runs `eval() + torch.no_grad()`
     to produce high-accuracy soft logits (`teacher_soft_logits.npz`) for Semi-Supervised KD.
"""

from __future__ import annotations

import csv
import os
import random
import re
import unicodedata
from typing import Dict, List, Tuple

INTENT_LABELS = [
    "LOG_EXPENSE",
    "LOG_INCOME",
    "QUERY_SUMMARY",
    "ADVICE_REQUEST",
]

CATEGORY_LABELS = [
    "AN_UONG",
    "DI_CHUYEN",
    "MUA_SAM",
    "HOA_DON",
    "GIAI_TRI",
    "HOC_TAP",
    "SUC_KHOE",
    "THU_NHAP",
    "KHAC",
]

# Synchronized 1-to-1 with Kotlin `VietnameseAmountParser.normalizeForModel`
AMOUNT_PATTERNS = [
    re.compile(r"(?i)(?<!\w)(\d{1,3})\s*(?:triệu|trieu|tr|củ|cu|m)\s*(\d{1,3})(?!\s*(?:k|nghìn|nghin|ngàn|ngan|cành|canh|đ|d|vnd|\w))"),
    re.compile(r"(?i)(?<!\w)(\d{1,3})\s*(?:triệu|trieu|tr|củ|cu)\s*(?:rưỡi|ruoi)(?!\w)"),
    re.compile(r"(?i)(?<!\w)(\d{1,3}(?:[.,]\d{1,3})?)\s*(?:triệu|trieu|tr|củ|cu|m)(?!\w)"),
    re.compile(r"(?i)(?<!\w)(\d{1,5})\s*k\s*(\d{1,2})(?!\w)"),
    re.compile(r"(?i)(?<!\w)(\d{1,5})\s*(?:k|nghìn|nghin|ngàn|ngan|cành|canh)\s*(?:rưỡi|ruoi)(?!\w)"),
    re.compile(r"(?i)(?<!\w)(\d{1,5}(?:[.,]\d{1,3})?)\s*(?:k|nghìn|nghin|ngàn|ngan|cành|canh)(?!\w)"),
    re.compile(r"(?i)(?<!\w)(\d{1,2})\s*(?:trăm|tram)\s*(?:rưỡi|ruoi)(?!\w)"),
    re.compile(r"(?i)(?<!\w)(\d{1,2})\s*(?:trăm|tram)\s*(\d{1,2})(?!\w)"),
    re.compile(r"(?i)(?<!\w)(\d{1,2})\s*(?:trăm|tram|xị|xi)(?!\w)"),
    re.compile(r"(?i)(?<!\d)(\d{1,3}(?:[.,]\d{3})+)\s*(?:vnđ|vnd|đồng|dong|đ|d)?(?!\w)"),
    re.compile(r"(?i)(?<!\d)(\d{3,10})\s*(?:vnđ|vnd|đồng|dong|đ)(?!\w)"),
    re.compile(r"(?i)(?<!\d)(\d{4,10})(?!\w)"),
]


def normalize_for_model(text: str) -> str:
    """Whitespace + Unicode NFC normalization matching Kotlin `VietnameseAmountParser.normalizeForModel`."""
    s = unicodedata.normalize("NFC", text.strip()).lower()
    for rx in AMOUNT_PATTERNS:
        s = rx.sub(" <num> ", s)
    s = re.sub(r"""[.,!?;:()\[\]"'/\\+\-_*]+""", " ", s)
    s = re.sub(r"\s+", " ", s).strip()
    return s


def strip_diacritics(text: str) -> str:
    s = text.replace("đ", "d").replace("Đ", "D")
    nfkd = unicodedata.normalize("NFD", s)
    return "".join(ch for ch in nfkd if unicodedata.category(ch) != "Mn")


SMALL_AMOUNTS = [
    "15k", "20k", "25k", "29k", "30k", "35k", "40k", "45k", "45k5", "50k",
    "55k", "60k", "65k", "75k", "80k", "95k", "120k", "150k", "180k",
    "30 nghìn", "45 ngàn", "50 cành", "45 canh", "50.000đ", "120.000đ", "2 trăm",
]

MEDIUM_AMOUNTS = [
    "150k", "200k", "250k", "320k", "350k", "450k", "500k", "680k", "750k",
    "850k", "1tr", "1tr2", "1.5tr", "1tr25", "2tr", "2 củ", "2 củ rưỡi",
    "350.000đ", "1.200.000đ", "400 nghìn", "2 trăm rưỡi", "3 xị", "500 cành",
]

LARGE_AMOUNTS = [
    "1tr5", "2tr", "2tr4", "3tr", "3tr5", "5tr", "8tr5", "10tr", "12tr",
    "12tr5", "15 triệu", "18tr", "20 củ", "2.500.000đ", "3.500.000 vnd", "1m5", "3m",
]

TIME_PREFIXES = [
    "", "", "", "sáng nay", "trưa nay", "chiều nay", "tối nay",
    "hôm nay", "hôm qua", "tối qua", "vừa", "mới", "sáng", "trưa", "tối", "tuần này",
]

PAYMENT_TAGS = [
    "", "", "", "",
    "bằng momo", "qua zalopay", "ck vcb", "quẹt thẻ", "tiền mặt", "chuyển khoản",
    "qua tpbank", "ví điện tử", "quét qr", "bằng ngân hàng",
]

# Clean, unambiguous Vietnamese finance catalog (~75% Train/Val, ~25% Strictly Held-Out)
ALL_EXPENSE_ITEMS: Dict[str, List[str]] = {
    "AN_UONG": [
        # --- 75% Train/Val ---
        "ăn bún bò", "ăn phở bò", "ăn cơm tấm", "ăn cơm trưa", "ăn bún chả",
        "ăn hủ tiếu", "ăn bánh mì", "ăn xôi sáng", "uống cà phê", "uống trà sữa",
        "cf highland", "cf sữa đá phúc long", "ts katinat", "đi bhx mua đồ ăn",
        "đi chợ mua rau thịt", "đi siêu thị mua đồ ăn", "ăn lẩu thái", "ăn gà rán",
        "uống nước mía", "mua bánh ngọt", "đặt grabfood cơm gà", "ăn tối ngoài quán",
        "ăn bún đậu mắm tôm", "ăn mì quảng", "nhậu ốc với bạn", "ăn pizza",
        "mua đồ ăn gs25", "ghé circle k mua nước", "winmart mua sữa tươi",
        "uống matcha đá xay", "uống trà chanh", "mua trái cây", "ăn buffet nướng",
        # --- 25% Held-Out ---
        "ăn kem mixue", "uống trà đào tocotoco", "ăn bánh cuốn nóng", "ăn bún riêu cua",
        "ăn mì cay cấp độ", "ăn sushi nhật", "đặt shopeefood bún thịt nướng",
        "uống sinh tố bơ", "ăn đêm hủ tiếu gõ", "uống cafe starbucks", "ăn chè thái",
    ],
    "DI_CHUYEN": [
        # --- 75% Train/Val ---
        "đổ xăng", "đổ xăng a95", "đổ đầy bình xăng", "đi grab đi làm", "đặt grabbike",
        "grabcar ra sân bay", "đặt xanh sm", "gọi bebike đi học", "đi taxi về nhà",
        "gửi xe máy", "giữ xe trung tâm", "đi xe buýt", "sửa xe máy", "thay nhớt xe",
        "rửa xe máy", "mua vé xe khách", "đi xe ôm", "nạp tiền gửi xe tháng",
        "bơm xe", "đóng phí cầu đường etc", "vé máy bay vietjet", "bảo dưỡng xe máy",
        # --- 25% Held-Out ---
        "đi taxi mai linh", "nạp thẻ tàu điện metro", "đặt vé máy bay vietnam airlines",
        "mua vé tàu hỏa", "vá lốp xe máy", "thay bugi xe máy", "gửi xe ô tô ở hầm",
    ],
    "MUA_SAM": [
        # --- 75% Train/Val ---
        "mua áo trên shopee", "săn sale shopee mall", "đặt hàng lazada", "chốt đơn tiktok shop",
        "mua quần jean", "mua áo khoác uniqlo", "mua giày thể thao", "mua túi xách",
        "mua balo laptop", "mua son môi", "mua kem chống nắng", "mua sữa rửa mặt skincare",
        "mua tai nghe bluetooth", "mua bàn phím cơ", "mua cáp sạc nhanh", "mua đồ gia dụng",
        "mua dầu gội sữa tắm", "mua quà sinh nhật", "mua quà giáng sinh", "mua đồng hồ",
        "mua ốp lưng điện thoại", "shopping cuối tuần",
        # --- 25% Held-Out ---
        "mua đồ trên tiki now", "mua váy zara", "mua giày nike", "mua dép crocs",
        "mua nước hoa", "mua chuột không dây logitech", "mua chăn ga gối nệm",
        "mua bình giữ nhiệt",
    ],
    "HOA_DON": [
        # --- 75% Train/Val ---
        "đóng tiền điện", "thanh toán tiền nước", "đóng tiền điện nước", "trả tiền nhà",
        "ck tiền nhà", "ck tiền phòng trọ", "đóng tiền phòng trọ", "đóng tiền wifi fpt",
        "cước internet vnpt", "nạp tiền điện thoại", "đăng ký gói 4g viettel",
        "gia hạn gói data 5g", "đóng phí quản lý chung cư", "tiền rác hàng tháng",
        "đổi bình gas", "đóng bảo hiểm y tế", "thanh toán hóa đơn điện", "trả tiền mạng",
        "đóng hóa đơn internet", "trả tiền thuê nhà tháng này",
        # --- 25% Held-Out ---
        "đóng cước điện thoại trả sau", "thanh toán hóa đơn điện lực evn", "trả tiền thuê căn hộ",
        "đóng phí dịch vụ chung cư", "đóng cước truyền hình cáp", "thanh toán hóa đơn nước sạch",
        "đóng phí bảo hiểm xe máy",
    ],
    "GIAI_TRI": [
        # --- 75% Train/Val ---
        "xem phim cgv", "mua vé xem phim lotte", "đặt vé galaxy cinema", "gia hạn netflix",
        "đăng ký spotify", "gia hạn youtube premium", "mua game trên steam", "nạp game",
        "đi hát karaoke", "chơi bida với bạn", "đi du lịch vũng tàu", "đặt phòng khách sạn",
        "đặt homestay đà lạt", "vé khu vui chơi", "đi chơi cuối tuần", "đi hẹn hò cuối tuần",
        "mua vé concert", "mua dung lượng icloud",
        # --- 25% Held-Out ---
        "đặt vé xem phim bhd star", "nạp game liên quân", "đi chơi bowling cuối tuần",
        "đặt phòng resort nghỉ dưỡng", "đi chơi boardgame", "mua vé công viên nước",
    ],
    "HOC_TAP": [
        # --- 75% Train/Val ---
        "đóng học phí", "mua khóa học udemy", "đăng ký khóa coursera", "mua sách chuyên ngành",
        "mua giáo trình đại học", "đi nhà sách fahasa", "mua vở và bút", "in tài liệu đồ án",
        "photocopy bài giảng", "đóng lệ phí thi ielts", "lệ phí thi toeic",
        "học phí tiếng anh", "mua văn phòng phẩm", "gia hạn chatgpt phục vụ học",
        "đóng bìa luận văn", "mua sách lập trình android",
        # --- 25% Held-Out ---
        "in tài liệu đồ án mobile", "mua máy tính học tập casio", "đóng tiền học thêm toán",
        "đăng ký thi chứng chỉ aws", "mua sách tài liệu ôn thi",
    ],
    "SUC_KHOE": [
        # --- 75% Train/Val ---
        "mua thuốc cảm", "nhà thuốc long châu", "mua thuốc ở pharmacity", "đi khám bệnh",
        "khám răng nha khoa", "lấy cao răng", "mua vitamin c", "mua thực phẩm chức năng",
        "đi xét nghiệm máu", "tiêm ngừa vắc xin", "đóng tiền tập gym", "thẻ tập yoga",
        "thuê sân cầu lông", "tiền sân đá bóng", "đi massage vai gáy", "cắt tóc nam",
        "khám mắt đo kính", "mua khẩu trang y tế",
        # --- 25% Held-Out ---
        "mua thuốc nhỏ mắt", "đóng tiền tập pilates", "thuê sân thể thao pickleball",
        "mua vé đi bơi tháng", "đi spa massage cổ vai", "đi khám tổng quát bệnh viện",
    ],
    "KHAC": [
        # --- 75% Train/Val ---
        "đi đám cưới bạn", "mừng cưới", "gửi tiền biếu bố mẹ", "từ thiện ủng hộ",
        "đóng quỹ lớp", "đóng quỹ nhóm đồ án", "gửi chuyển phát nhanh", "phí chuyển khoản",
        "mua thức ăn cho mèo", "tiêm phòng cho cún", "chi phí phát sinh", "làm lại giấy tờ",
        "rửa ảnh thẻ", "phí công chứng giấy tờ",
        # --- 25% Held-Out ---
        "mừng tân gia nhà bạn", "mua cát vệ sinh cho mèo", "gửi bưu phẩm giao hàng nhanh",
        "lì xì cho cháu", "mua hoa tươi tặng mẹ",
    ],
}

# Clean, unambiguous income templates (boosted volume + clear income cues)
ALL_INCOME_TEMPLATES = [
    # --- 75% Train/Val ---
    "nhận lương {amt}",
    "lương tháng này về {amt}",
    "ting ting lương công ty {amt}",
    "nhận lương thực tập {amt}",
    "được thưởng dự án {amt}",
    "nhận thưởng tết {amt}",
    "làm freelance được {amt}",
    "nhận tiền làm thêm {amt}",
    "nhận tiền dạy thêm {amt}",
    "bán hàng online thu về {amt}",
    "được hoàn tiền shopee cashback {amt}",
    "mẹ cho tiền sinh hoạt {amt}",
    "bố gửi trợ cấp {amt}",
    "nhận học bổng {amt}",
    "nhận tiền lãi tiết kiệm {amt}",
    "bạn trả nợ {amt}",
    "được nhận lì xì {amt}",
    "thu nhập phụ {amt}",
    "thu nhập làm thêm {amt}",
    "nhận tiền bán hàng {amt}",
    "công ty chuyển khoản lương {amt}",
    # --- 25% Held-Out (unseen income phrasing, unambiguous!) ---
    "bán đồ cũ thu về {amt}",
    "gia đình gửi tiền sinh hoạt {amt}",
    "nhận tiền cổ tức {amt}",
    "nhận tiền khách trả dự án {amt}",
    "nhận lương làm thêm bán thời gian {amt}",
    "nhận tiền hoa hồng bán hàng {amt}",
    "được thưởng hiệu suất tháng {amt}",
]

QUERY_TIME_PHRASES = [
    "hôm nay", "hôm qua", "tuần này", "tháng này", "tháng trước",
    "tháng 10", "tháng 11", "tháng 12", "sáng nay", "",
]

ALL_CATEGORY_QUERY_TERMS: Dict[str, List[str]] = {
    "AN_UONG": ["ăn uống", "tiền ăn", "cà phê trà sữa", "đồ ăn", "ăn vặt", "siêu thị bách hóa xanh"],
    "DI_CHUYEN": ["di chuyển", "đổ xăng", "đi lại", "grab taxi", "gửi xe sửa xe", "xăng xe"],
    "MUA_SAM": ["mua sắm", "quần áo", "shopee", "shopping online", "mỹ phẩm", "tiktok shop lazada"],
    "HOA_DON": ["hóa đơn", "tiền điện nước", "tiền nhà", "tiền phòng trọ", "wifi internet", "điện nước mạng"],
    "GIAI_TRI": ["giải trí", "xem phim", "đi chơi", "du lịch", "game netflix", "karaoke bida"],
    "HOC_TAP": ["học tập", "học phí", "sách vở", "khóa học online", "tài liệu giáo trình", "lệ phí thi"],
    "SUC_KHOE": ["sức khỏe", "thuốc men", "tập gym", "khám bệnh nha khoa", "thể thao cầu lông", "nhà thuốc"],
    "THU_NHAP": ["thu nhập", "tiền lương", "tổng thu", "lương thưởng", "tiền freelance", "khoản thu về"],
    "KHAC": ["tổng chi tiêu", "tiêu", "chi", "tổng cộng", "mọi khoản chi", "toàn bộ chi tiêu"],
}

ALL_QUERY_TEMPLATES = [
    # --- 75% Train/Val ---
    "{time} {cat} hết bao nhiêu?",
    "tổng {cat} {time} là bao nhiêu?",
    "thống kê {cat} {time}",
    "{time} tôi đã chi cho {cat} bao nhiêu tiền?",
    "kiểm tra chi tiêu {cat} {time}",
    "{time} tốn bao nhiêu cho {cat} rồi?",
    "xem giúp mình {cat} {time} hết bao nhiêu",
    "{cat} {time} đã dùng hết bao nhiêu ngân sách?",
    # --- 25% Held-Out ---
    "cho tôi xem tổng {cat} trong {time}",
    "mình tiêu hết bao nhiêu tiền vào {cat} {time} vậy?",
    "báo cáo chi tiêu mục {cat} {time} đi",
]

GENERAL_QUERY_TEMPLATES = [
    "{time} tiêu bao nhiêu rồi?",
    "{time} tôi chi hết bao nhiêu tiền?",
    "tổng chi tiêu {time} là bao nhiêu?",
    "tổng kết thu chi {time}",
    "thống kê chi tiêu {time}",
    "{time} đã tiêu những gì?",
    "số dư {time} còn bao nhiêu?",
    "tổng thu nhập {time} được bao nhiêu?",
    "xem báo cáo chi tiêu {time}",
    "{time} chi nhiều nhất mục nào?",
]

ALL_ADVICE_TEMPLATES = [
    # --- 75% Train/Val ---
    "tháng này tôi tiêu hoang mục nào?",
    "lập kế hoạch tiết kiệm với {amt} còn lại",
    "tư vấn cách tiết kiệm tiền tháng này",
    "tôi nên cắt giảm khoản chi nào?",
    "phân tích thói quen chi tiêu của tôi",
    "đánh giá sức khỏe tài chính giúp tôi",
    "gợi ý chi tiêu hợp lý cho cuối tháng",
    "cho tôi lời khuyên quản lý tài chính",
    "làm sao để không bị vượt ngân sách ăn uống tháng này?",
    "cân đối thu chi giúp mình để dành được {amt} mỗi tháng",
    "tối ưu hóa hạn mức chi tiêu tháng này kiểu gì?",
    "mục nào đang ngốn tiền nhất, tư vấn cắt giảm giúp mình",
    "còn đúng {amt} đến cuối tháng thì mỗi ngày nên xài bao nhiêu?",
    "hướng dẫn mình lập quỹ dự phòng khẩn cấp cho sinh viên",
    # --- 25% Held-Out ---
    "tháng này mình chi tiêu như vậy có ổn không, cho lời khuyên đi",
    "mình đang vung tay quá trán vào mua sắm online, nên làm gì?",
    "nhận xét tình hình tài chính tháng này và tư vấn giúp mình",
    "chỉ mình cách tiết kiệm tiền mua laptop trong 6 tháng với",
]


def _split_list(items: List[str], train_frac: float = 0.75) -> Tuple[List[str], List[str]]:
    cut = max(1, int(round(len(items) * train_frac)))
    if cut >= len(items):
        cut = len(items) - 1
    return items[:cut], items[cut:]


def maybe_casual(text: str, rng: random.Random, drop_accent_prob: float = 0.20) -> str:
    s = re.sub(r"\s+", " ", text).strip()
    if rng.random() < drop_accent_prob:
        s = strip_diacritics(s)
    if rng.random() < 0.20 and s.endswith("?"):
        s = s[:-1]
    return re.sub(r"\s+", " ", s).strip()


def _sample_expense_utterance(
    cat: str,
    item_pool: List[str],
    rng: random.Random,
    include_payment: bool = True,
    drop_accent_prob: float = 0.18,
) -> str:
    amt_pool = SMALL_AMOUNTS if cat in ("AN_UONG", "DI_CHUYEN") else (
        LARGE_AMOUNTS if cat == "HOA_DON" else MEDIUM_AMOUNTS
    )
    phrase = rng.choice(item_pool)
    amt = rng.choice(amt_pool)
    prefix = rng.choice(TIME_PREFIXES)
    payment = rng.choice(PAYMENT_TAGS) if include_payment else ""
    verb_lead = rng.choice(["", "", "", "vừa ", "mới ", "tôi ", "mình ", "nay "])
    connector = rng.choice([" ", " ", " hết ", " mất ", " tốn ", " giá "])
    r = rng.random()
    if r < 0.16:
        raw = f"{prefix} {amt} {phrase} {payment}"
    elif r < 0.30:
        raw = f"{verb_lead}{phrase} {payment}{connector}{amt}"
    else:
        raw = f"{prefix} {verb_lead}{phrase}{connector}{amt} {payment}"
    return maybe_casual(raw, rng, drop_accent_prob=drop_accent_prob)


def generate_semi_supervised_splits(
    seed: int = 42,
    num_unlabeled: int = 20000,
) -> Tuple[
    List[Tuple[str, str, str]],
    List[Tuple[str, str, str]],
    List[Tuple[str, str, str]],
    List[str],
]:
    rng = random.Random(seed)

    train_expense_pools: Dict[str, List[str]] = {}
    heldout_expense_pools: Dict[str, List[str]] = {}
    for cat, items in ALL_EXPENSE_ITEMS.items():
        tr, ho = _split_list(items, 0.75)
        train_expense_pools[cat] = tr
        heldout_expense_pools[cat] = ho

    train_income_tpls, heldout_income_tpls = _split_list(ALL_INCOME_TEMPLATES, 0.75)
    train_query_tpls, heldout_query_tpls = _split_list(ALL_QUERY_TEMPLATES, 0.75)
    train_advice_tpls, heldout_advice_tpls = _split_list(ALL_ADVICE_TEMPLATES, 0.75)

    train_q_terms: Dict[str, List[str]] = {}
    heldout_q_terms: Dict[str, List[str]] = {}
    for cat, terms in ALL_CATEGORY_QUERY_TERMS.items():
        tr, ho = _split_list(terms, 0.67)
        train_q_terms[cat] = tr
        heldout_q_terms[cat] = ho

    # 1) Balanced Labeled Pool (~3,250 -> ~2,730 train_labeled + ~520 val_labeled)
    core_seen = set()
    core_rows: List[Tuple[str, str, str]] = []

    def add_core(text: str, intent: str, category: str) -> bool:
        k = (normalize_for_model(text), intent, category)
        if text and k not in core_seen:
            core_seen.add(k)
            core_rows.append((text, intent, category))
            return True
        return False

    for cat, items in train_expense_pools.items():
        target = 230 if cat in ("AN_UONG", "DI_CHUYEN", "MUA_SAM", "HOA_DON") else 190
        cnt, tries = 0, 0
        while cnt < target and tries < target * 12:
            tries += 1
            s = _sample_expense_utterance(cat, items, rng, include_payment=True, drop_accent_prob=0.20)
            if add_core(s, "LOG_EXPENSE", cat):
                cnt += 1

    # Boosted LOG_INCOME (~650) for strong recall & balanced Teacher gradients
    cnt, tries = 0, 0
    while cnt < 650 and tries < 7000:
        tries += 1
        tpl = rng.choice(train_income_tpls)
        amt = rng.choice(LARGE_AMOUNTS if rng.random() < 0.7 else MEDIUM_AMOUNTS)
        prefix = rng.choice(["", "", "hôm nay", "sáng nay", "hôm qua", "vừa", "mới", "tháng này"])
        pay = rng.choice(["", "", "", "về ngân hàng", "qua vcb", "về ví momo", "tiền mặt"])
        s = maybe_casual(f"{prefix} {tpl.format(amt=amt)} {pay}", rng, drop_accent_prob=0.20)
        if add_core(s, "LOG_INCOME", "THU_NHAP"):
            cnt += 1

    for cat, terms in train_q_terms.items():
        cnt, tries = 0, 0
        while cnt < 55 and tries < 900:
            tries += 1
            s = maybe_casual(
                rng.choice(train_query_tpls).format(time=rng.choice(QUERY_TIME_PHRASES), cat=rng.choice(terms)),
                rng,
                drop_accent_prob=0.20,
            )
            if add_core(s, "QUERY_SUMMARY", cat):
                cnt += 1

    cnt, tries = 0, 0
    while cnt < 130 and tries < 1400:
        tries += 1
        raw = rng.choice(GENERAL_QUERY_TEMPLATES).format(time=rng.choice(QUERY_TIME_PHRASES))
        cat = "THU_NHAP" if "thu nhập" in raw.lower() else "KHAC"
        if add_core(maybe_casual(raw, rng, drop_accent_prob=0.20), "QUERY_SUMMARY", cat):
            cnt += 1

    adv_pre = ["", "", "nhờ finmate ", "bạn ơi ", "trợ lý ơi ", "giúp mình "]
    adv_suf = ["", "", " nhé", " giúp mình với", " nha"]
    cnt, tries = 0, 0
    while cnt < 340 and tries < 4000:
        tries += 1
        amt = rng.choice(["500k", "800k", "1tr", "1tr5", "2tr"])
        raw = f"{rng.choice(adv_pre)}{rng.choice(train_advice_tpls).format(amt=amt)}{rng.choice(adv_suf)}"
        cat = "AN_UONG" if "ăn uống" in raw.lower() else ("MUA_SAM" if "mua sắm" in raw.lower() else "KHAC")
        if add_core(maybe_casual(raw, rng, drop_accent_prob=0.20), "ADVICE_REQUEST", cat):
            cnt += 1

    buckets: Dict[Tuple[str, str], List[Tuple[str, str, str]]] = {}
    for row in core_rows:
        buckets.setdefault((row[1], row[2]), []).append(row)
    train_labeled, val_labeled = [], []
    for _, group in buckets.items():
        rng.shuffle(group)
        cut = max(1, int(len(group) * 0.84))
        train_labeled.extend(group[:cut])
        val_labeled.extend(group[cut:])
    rng.shuffle(train_labeled)
    rng.shuffle(val_labeled)

    # 2) Build Hard Generalization Test Set (~750):
    # 65% strictly held-out new phrases + 35% unseen casual/no-diacritic combinations (zero leakage!)
    test_seen = set()
    test_hard: List[Tuple[str, str, str]] = []

    def add_test(text: str, intent: str, category: str) -> bool:
        norm = normalize_for_model(text)
        if text and norm not in test_seen and (norm, intent, category) not in core_seen:
            test_seen.add(norm)
            test_hard.append((text, intent, category))
            return True
        return False

    for cat in ALL_EXPENSE_ITEMS:
        target = 54
        cnt, tries = 0, 0
        while cnt < target and tries < target * 16:
            tries += 1
            pool = heldout_expense_pools[cat] if rng.random() < 0.65 else train_expense_pools[cat]
            s = _sample_expense_utterance(cat, pool, rng, include_payment=True, drop_accent_prob=0.28)
            if add_test(s, "LOG_EXPENSE", cat):
                cnt += 1

    cnt, tries = 0, 0
    while cnt < 110 and tries < 2200:
        tries += 1
        tpl = rng.choice(heldout_income_tpls if rng.random() < 0.65 else train_income_tpls)
        amt = rng.choice(LARGE_AMOUNTS if rng.random() < 0.7 else MEDIUM_AMOUNTS)
        prefix = rng.choice(["", "hôm nay", "vừa", "sáng nay", "mới", "tháng này"])
        pay = rng.choice(["", "", "về ngân hàng", "qua vcb", "tiền mặt"])
        s = maybe_casual(f"{prefix} {tpl.format(amt=amt)} {pay}", rng, drop_accent_prob=0.28)
        if add_test(s, "LOG_INCOME", "THU_NHAP"):
            cnt += 1

    for cat in ALL_CATEGORY_QUERY_TERMS:
        cnt, tries = 0, 0
        while cnt < 14 and tries < 500:
            tries += 1
            terms = heldout_q_terms[cat] if rng.random() < 0.65 else train_q_terms[cat]
            tpl = rng.choice(heldout_query_tpls if rng.random() < 0.55 else train_query_tpls)
            s = maybe_casual(
                tpl.format(time=rng.choice(QUERY_TIME_PHRASES), cat=rng.choice(terms)),
                rng,
                drop_accent_prob=0.24,
            )
            if add_test(s, "QUERY_SUMMARY", cat):
                cnt += 1

    cnt, tries = 0, 0
    while cnt < 85 and tries < 1800:
        tries += 1
        amt = rng.choice(["600k", "800k", "1tr2", "2tr5", "3 triệu"])
        tpl = rng.choice(heldout_advice_tpls if rng.random() < 0.65 else train_advice_tpls)
        raw = f"{rng.choice(adv_pre)}{tpl.format(amt=amt)}{rng.choice(adv_suf)}"
        cat = "AN_UONG" if "ăn uống" in raw.lower() else ("MUA_SAM" if "mua sắm" in raw.lower() else "KHAC")
        if add_test(maybe_casual(raw, rng, drop_accent_prob=0.24), "ADVICE_REQUEST", cat):
            cnt += 1

    rng.shuffle(test_hard)

    # 3) Large Balanced Unlabeled Transfer Set (20,000 sentences, strictly disjoint from test_hard)
    extra_companions = [
        "", "", "", "", "với bạn", "cùng đồng nghiệp", "cho gia đình",
        "ở quận 1", "gần công ty", "gần trường", "cuối tuần", "buổi sáng", "buổi tối",
    ]
    unlabeled_seen = set()
    unlabeled: List[str] = []

    def add_unlabeled(text: str) -> bool:
        clean = re.sub(r"\s+", " ", text).strip()
        norm = normalize_for_model(clean)
        if clean and norm not in test_seen and clean.lower() not in unlabeled_seen:
            unlabeled_seen.add(clean.lower())
            unlabeled.append(clean)
            return True
        return False

    expense_cats = list(ALL_EXPENSE_ITEMS.keys())
    query_cats = list(ALL_CATEGORY_QUERY_TERMS.keys())
    tries = 0
    max_tries = num_unlabeled * 8

    while len(unlabeled) < num_unlabeled and tries < max_tries:
        tries += 1
        p = rng.random()
        if p < 0.56:
            cat = rng.choice(expense_cats)
            s = _sample_expense_utterance(cat, ALL_EXPENSE_ITEMS[cat], rng, include_payment=True, drop_accent_prob=0.22)
            comp = rng.choice(extra_companions)
            if comp:
                s = maybe_casual(f"{s} {comp}", rng, drop_accent_prob=0.10)
            add_unlabeled(s)
        elif p < 0.74:
            tpl = rng.choice(ALL_INCOME_TEMPLATES)
            amt = rng.choice(LARGE_AMOUNTS if rng.random() < 0.65 else MEDIUM_AMOUNTS)
            pre = rng.choice(TIME_PREFIXES)
            pay = rng.choice(["", "", "về ngân hàng", "qua vcb", "về momo", "tiền mặt"])
            s = maybe_casual(f"{pre} {tpl.format(amt=amt)} {pay}", rng, drop_accent_prob=0.22)
            add_unlabeled(s)
        elif p < 0.89:
            if rng.random() < 0.72:
                cat = rng.choice(query_cats)
                raw = rng.choice(ALL_QUERY_TEMPLATES).format(
                    time=rng.choice(QUERY_TIME_PHRASES),
                    cat=rng.choice(ALL_CATEGORY_QUERY_TERMS[cat]),
                )
            else:
                raw = rng.choice(GENERAL_QUERY_TEMPLATES).format(time=rng.choice(QUERY_TIME_PHRASES))
            add_unlabeled(maybe_casual(raw, rng, drop_accent_prob=0.20))
        else:
            amt = rng.choice(["400k", "500k", "800k", "1tr", "1tr5", "2tr", "3tr", "5 triệu"])
            raw = f"{rng.choice(adv_pre)}{rng.choice(ALL_ADVICE_TEMPLATES).format(amt=amt)}{rng.choice(adv_suf)}"
            add_unlabeled(maybe_casual(raw, rng, drop_accent_prob=0.20))

    rng.shuffle(unlabeled)
    return train_labeled, val_labeled, test_hard, unlabeled


def save_labeled_csv(path: str, rows: List[Tuple[str, str, str]]) -> None:
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(["text", "normalized_text", "intent", "category"])
        for text, intent, category in rows:
            w.writerow([text, normalize_for_model(text), intent, category])


def save_unlabeled_csv(path: str, texts: List[str]) -> None:
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="") as f:
        w = csv.writer(f)
        w.writerow(["text", "normalized_text"])
        for text in texts:
            w.writerow([text, normalize_for_model(text)])


def main():
    base_dir = os.path.dirname(__file__) if "__file__" in globals() else "."
    out_dir = os.path.join(base_dir, "data")
    train_l, val_l, test_h, unl = generate_semi_supervised_splits(seed=42, num_unlabeled=20000)
    save_labeled_csv(os.path.join(out_dir, "train_labeled.csv"), train_l)
    save_labeled_csv(os.path.join(out_dir, "val_labeled.csv"), val_l)
    save_labeled_csv(os.path.join(out_dir, "test_hard.csv"), test_h)
    save_unlabeled_csv(os.path.join(out_dir, "unlabeled_transfer.csv"), unl)
    print(
        f"Done! train_labeled={len(train_l)}, val_labeled={len(val_l)}, "
        f"test_hard={len(test_h)}, unlabeled_transfer={len(unl)}"
    )


if __name__ == "__main__":
    main()
