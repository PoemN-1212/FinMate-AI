"""
FinMate AI — Semi-Supervised Knowledge Distillation Dataset Generator (Phase 2)
-------------------------------------------------------------------------------
Implements the two-part dataset strategy for BERT (PhoBERT) -> TextCNN distillation:

1. Labeled Clean Set (~2,600 sentences):
   - `train_labeled.csv` (~1,650): Clean core labeled examples across 4 intents x 9 categories.
   - `val_labeled.csv`   (~350):   Validation split for early stopping & checkpoint selection.
   - `test_hard.csv`     (~650):   Held-out generalization benchmark containing unseen dishes,
     brands, slang ("50 canh", "ck tien nha 3tr5", "ting ting"), and casual/no-accent typing.

2. Large Unlabeled Transfer Set (`unlabeled_transfer.csv` — 20,000 sentences):
   - No ground-truth hard labels needed!
   - Rich combinatorial combinations of verbs + items/brands + amounts + wallets/banks +
     time expressions + slang + casual diacritic drops.
   - Teacher `PhoBERT-base-v2` runs inference (`eval() + torch.no_grad()`) over BOTH the
     labeled train set and all 20,000 unlabeled sentences to produce soft logits for Student KD.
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
    """Whitespace + Unicode normalization matching Kotlin `VietnameseAmountParser.normalizeForModel`."""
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

# ---------- CORE LABELED ITEMS (Train + Val) ----------
CORE_EXPENSE_ITEMS: Dict[str, List[str]] = {
    "AN_UONG": [
        "ăn bún bò", "ăn phở bò", "ăn cơm tấm", "ăn cơm trưa", "ăn bún chả",
        "ăn hủ tiếu", "ăn bánh mì", "ăn xôi sáng", "uống cà phê", "uống trà sữa",
        "đi chợ mua rau thịt", "đi siêu thị mua đồ ăn", "ăn lẩu", "ăn gà rán",
        "uống nước mía", "mua bánh ngọt", "đặt đồ ăn trưa", "ăn tối ngoài quán",
    ],
    "DI_CHUYEN": [
        "đổ xăng", "đổ xăng a95", "đi grab đi làm", "đặt grabbike", "đi taxi",
        "gửi xe máy", "đi xe buýt", "sửa xe máy", "thay nhớt xe", "rửa xe",
        "mua vé xe khách", "đi xe ôm", "nạp tiền gửi xe tháng", "bơm xe",
    ],
    "MUA_SAM": [
        "mua áo trên shopee", "đặt hàng lazada", "mua quần jean", "mua giày thể thao",
        "mua túi xách", "mua son môi", "mua kem chống nắng", "mua tai nghe",
        "mua bàn phím", "mua cáp sạc", "mua đồ gia dụng", "mua dầu gội sữa tắm",
        "mua quà sinh nhật", "mua áo khoác",
    ],
    "HOA_DON": [
        "đóng tiền điện", "thanh toán tiền nước", "đóng tiền điện nước", "trả tiền nhà",
        "đóng tiền phòng trọ", "đóng tiền wifi", "cước internet", "nạp tiền điện thoại",
        "đăng ký gói 4g", "đóng phí quản lý", "tiền rác hàng tháng", "đổi bình gas",
        "đóng bảo hiểm y tế",
    ],
    "GIAI_TRI": [
        "xem phim cgv", "mua vé xem phim", "gia hạn netflix", "đăng ký spotify",
        "mua game", "đi hát karaoke", "chơi bida", "đi du lịch", "đặt phòng khách sạn",
        "vé khu vui chơi", "đi chơi cuối tuần", "nạp game",
    ],
    "HOC_TAP": [
        "đóng học phí", "mua khóa học online", "mua sách chuyên ngành", "mua giáo trình",
        "mua vở và bút", "in tài liệu", "photocopy bài giảng", "đóng lệ phí thi",
        "học phí tiếng anh", "mua văn phòng phẩm",
    ],
    "SUC_KHOE": [
        "mua thuốc cảm", "đi khám bệnh", "khám răng nha khoa", "mua vitamin",
        "đi xét nghiệm máu", "đóng tiền tập gym", "thẻ tập yoga", "thuê sân cầu lông",
        "tiền sân đá bóng", "đi massage", "cắt tóc",
    ],
    "KHAC": [
        "đi đám cưới bạn", "mừng cưới", "biếu bố mẹ", "từ thiện ủng hộ",
        "đóng quỹ lớp", "gửi chuyển phát nhanh", "phí chuyển khoản", "mua thức ăn cho mèo",
        "chi phí phát sinh", "làm lại giấy tờ",
    ],
}

# ---------- EXTENDED / UNSEEN ITEMS (Used in Unlabeled Transfer Set + Hard Test Set) ----------
# Many of these phrases NEVER appear in CORE_EXPENSE_ITEMS, so TextCNN (No KD) struggles on them
# while PhoBERT Teacher transfers semantic knowledge into TextCNN (+ KD) via the 20k unlabeled set!
EXTENDED_EXPENSE_ITEMS: Dict[str, List[str]] = {
    "AN_UONG": [
        "cf highland", "cf sữa đá phúc long", "ts katinat", "kem mixue", "trà đào tocotoco",
        "đi bhx mua thực phẩm", "mua đồ ăn gs25", "ghé circle k mua nước", "winmart mua sữa tươi",
        "ăn bún đậu mắm tôm", "ăn mì quảng", "ăn bánh cuốn nóng", "ăn bún riêu cua",
        "ăn mì cay cấp độ", "nhậu ốc với đồng nghiệp", "ăn buffet nướng bbq", "ăn pizza hut",
        "ăn sushi nhật", "đặt grabfood cơm gà xối mỡ", "shopeefood bún thịt nướng",
        "sinh tố bơ vỉa hè", "matcha đá xay", "trà chanh chém gió", "mua trái cây nhập khẩu",
        "ăn đêm hủ tiếu gõ", "uống starbucks", "ăn chè thái", "mua bánh tráng trộn",
    ],
    "DI_CHUYEN": [
        "đặt xanh sm đi sân bay", "gọi bebike đi học", "grabcar về quê", "taxi mai linh",
        "nạp thẻ metro số 1", "vé máy bay vietjet", "đặt vé vietnam airlines", "vé tàu hỏa thống nhất",
        "đóng phí cầu đường etc", "vá lốp xe giữa đường", "bảo dưỡng xe honda", "thay bugi xe máy",
        "giữ xe trung tâm thương mại", "đậu xe ô tô hầm", "đổ đầy bình xăng ron 95", "xe buýt nhanh",
    ],
    "MUA_SAM": [
        "chốt đơn tiktok shop", "săn sale shopee mall", "mua đồ tiki now", "mua áo uniqlo",
        "mua váy zara", "mua giày nike", "mua dép crocs", "mua balo chống sốc laptop",
        "mua nước hoa chính hãng", "mua sữa rửa mặt skincare", "mua chuột không dây logitech",
        "mua ốp lưng iphone", "mua đồng hồ thông minh", "mua chăn ga gối nệm",
        "mua quà giáng sinh cho người yêu", "shopping aeon mall", "mua bình giữ nhiệt locknlock",
    ],
    "HOA_DON": [
        "ck tiền nhà", "ck tiền phòng trọ", "cước mạng fpt telecom", "đóng internet vnpt",
        "gia hạn gói data 5g viettel", "cước điện thoại trả sau mobifone", "thanh toán hóa đơn evn",
        "trả tiền thuê căn hộ", "phí dịch vụ chung cư", "đóng tiền gửi xe chung cư",
        "thanh toán hóa đơn nước sạch", "đóng bảo hiểm xe máy", "đóng bảo hiểm nhân thọ",
    ],
    "GIAI_TRI": [
        "vé phim lotte cinema", "xem phim galaxy", "đặt vé bhd star", "gia hạn youtube premium",
        "mua dung lượng icloud", "mua game trên steam", "nạp quân huy liên quân",
        "đi bowling cuối tuần", "đặt homestay đà lạt", "book resort vũng tàu",
        "mua vé concert ca nhạc", "đi cafe boardgame", "đi hẹn hò cuối tuần", "vé công viên nước",
    ],
    "HOC_TAP": [
        "mua khóa học udemy", "đăng ký coursera", "đi nhà sách fahasa", "đóng bìa luận văn tốt nghiệp",
        "in đồ án mobile", "lệ phí thi ielts", "đăng ký thi toeic", "gia hạn chatgpt phục vụ học",
        "mua sách lập trình kotlin android", "mua máy tính casio", "đóng tiền học thêm toán",
        "đăng ký thi chứng chỉ aws", "mua tài liệu ôn thi",
    ],
    "SUC_KHOE": [
        "nhà thuốc long châu", "mua thuốc ở pharmacity", "lấy cao răng nha khoa",
        "mua thực phẩm chức năng omega 3", "tiêm ngừa vắc xin cúm", "khám mắt đo kính cận",
        "mua thuốc nhỏ mắt", "mua khẩu trang y tế", "tập pilates", "thuê sân pickleball",
        "mua vé bơi tháng", "đi spa gội đầu dưỡng sinh", "khám tổng quát bệnh viện",
    ],
    "KHAC": [
        "mừng tân gia nhà bạn", "đóng quỹ nhóm đồ án", "tiêm phòng cho cún cưng",
        "mua cát vệ sinh mèo", "rửa ảnh thẻ gấp", "phí công chứng giấy tờ",
        "gửi hàng giao hàng nhanh", "tiền lì xì cháu", "ủng hộ đồng bào", "mua hoa tươi tặng mẹ",
    ],
}

CORE_INCOME_TEMPLATES = [
    "nhận lương {amt}",
    "lương tháng này về {amt}",
    "được thưởng dự án {amt}",
    "làm freelance được {amt}",
    "nhận tiền làm thêm {amt}",
    "bán hàng online thu về {amt}",
    "mẹ cho tiền sinh hoạt {amt}",
    "nhận học bổng {amt}",
    "tiền lãi tiết kiệm {amt}",
    "bạn trả nợ {amt}",
    "thu nhập phụ {amt}",
]

EXTENDED_INCOME_TEMPLATES = [
    "ting ting lương công ty {amt}",
    "ck lương thực tập về tài khoản {amt}",
    "thưởng tết âm lịch {amt}",
    "tiền dạy thêm tiếng anh {amt}",
    "bán đồ cũ thanh lý được {amt}",
    "được hoàn tiền shopee cashback {amt}",
    "bố gửi trợ cấp hàng tháng {amt}",
    "gia đình ck tiền đóng học {amt}",
    "nhận cổ tức chứng khoán {amt}",
    "nhận lì xì đầu năm {amt}",
    "khách thanh toán dự án web {amt}",
    "lương part-time quán cafe {amt}",
    "nhận tiền hoa hồng bán hàng {amt}",
]

QUERY_TIME_PHRASES = [
    "hôm nay", "hôm qua", "tuần này", "tháng này", "tháng trước",
    "tháng 10", "tháng 11", "tháng 12", "sáng nay", "",
]

CORE_CATEGORY_QUERY_TERMS: Dict[str, List[str]] = {
    "AN_UONG": ["ăn uống", "tiền ăn", "đồ ăn"],
    "DI_CHUYEN": ["di chuyển", "đổ xăng", "đi lại"],
    "MUA_SAM": ["mua sắm", "quần áo", "shopee"],
    "HOA_DON": ["hóa đơn", "tiền điện nước", "tiền nhà"],
    "GIAI_TRI": ["giải trí", "xem phim", "đi chơi"],
    "HOC_TAP": ["học tập", "học phí", "sách vở"],
    "SUC_KHOE": ["sức khỏe", "thuốc men", "tập gym"],
    "THU_NHAP": ["thu nhập", "tiền lương", "tổng thu"],
    "KHAC": ["tổng chi tiêu", "tiêu", "chi"],
}

EXTENDED_CATEGORY_QUERY_TERMS: Dict[str, List[str]] = {
    "AN_UONG": ["cà phê trà sữa", "ăn vặt", "siêu thị bách hóa xanh"],
    "DI_CHUYEN": ["grab taxi", "gửi xe sửa xe", "xăng xe"],
    "MUA_SAM": ["shopping online", "mỹ phẩm", "tiktok shop lazada"],
    "HOA_DON": ["tiền phòng trọ", "wifi internet", "điện nước mạng"],
    "GIAI_TRI": ["du lịch nghỉ dưỡng", "game netflix", "karaoke bida"],
    "HOC_TAP": ["khóa học online", "tài liệu giáo trình", "lệ phí thi"],
    "SUC_KHOE": ["khám bệnh nha khoa", "thể thao cầu lông", "nhà thuốc"],
    "THU_NHAP": ["lương thưởng", "tiền freelance", "khoản thu về"],
    "KHAC": ["tổng cộng", "mọi khoản chi", "toàn bộ chi tiêu"],
}

CORE_QUERY_TEMPLATES = [
    "{time} {cat} hết bao nhiêu?",
    "tổng {cat} {time} là bao nhiêu?",
    "thống kê {cat} {time}",
    "{time} tôi đã chi cho {cat} bao nhiêu tiền?",
    "kiểm tra chi tiêu {cat} {time}",
]

EXTENDED_QUERY_TEMPLATES = [
    "{time} tốn bao nhiêu cho {cat} rồi?",
    "xem giúp mình {cat} {time} hết mấy trăm mấy triệu",
    "{cat} {time} đã dùng hết bao nhiêu ngân sách?",
    "cho tôi xem tổng {cat} trong {time}",
    "mình tiêu hết bao nhiêu tiền vào {cat} {time} vậy?",
    "báo cáo mục {cat} {time} đi",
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

CORE_ADVICE_TEMPLATES = [
    "tháng này tôi tiêu hoang mục nào?",
    "lập kế hoạch tiết kiệm với {amt} còn lại",
    "tư vấn cách tiết kiệm tiền tháng này",
    "tôi nên cắt giảm khoản chi nào?",
    "phân tích thói quen chi tiêu của tôi",
    "đánh giá sức khỏe tài chính giúp tôi",
    "gợi ý chi tiêu hợp lý cho cuối tháng",
    "cho tôi lời khuyên quản lý tài chính",
]

EXTENDED_ADVICE_TEMPLATES = [
    "làm sao để không bị vượt ngân sách ăn uống tháng này?",
    "tháng này mình chi tiêu như vậy có ổn áp không?",
    "cân đối thu chi giúp mình để dành được {amt} mỗi tháng",
    "tối ưu hóa hạn mức chi tiêu tháng này kiểu gì?",
    "mục nào đang ngốn tiền nhất, tư vấn cắt giảm giúp mình",
    "còn đúng {amt} đến cuối tháng thì mỗi ngày nên xài tối đa bao nhiêu?",
    "mình đang vung tay quá trán vào mua sắm online, nên làm gì?",
    "hướng dẫn mình lập quỹ dự phòng khẩn cấp cho sinh viên",
    "nhận xét tình hình tài chính tháng này và cho lời khuyên đi",
    "chỉ mình cách tiết kiệm mua laptop trong 6 tháng với",
]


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
    if r < 0.18:
        raw = f"{prefix} {amt} {phrase} {payment}"
    elif r < 0.32:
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
    """
    Returns:
      - train_labeled (~1,650): (text, intent, category)
      - val_labeled   (~350):   (text, intent, category)
      - test_hard     (~650):   (text, intent, category) — strictly unseen lexical combos!
      - unlabeled     (20,000): list of raw_text (NO hard labels!)
    """
    rng = random.Random(seed)

    # 1) Build Core Labeled Pool (~2,000 -> split into ~1,650 train_labeled + ~350 val_labeled)
    core_seen = set()
    core_rows: List[Tuple[str, str, str]] = []

    def add_core(text: str, intent: str, category: str) -> bool:
        k = (normalize_for_model(text), intent, category)
        if text and k not in core_seen:
            core_seen.add(k)
            core_rows.append((text, intent, category))
            return True
        return False

    for cat, items in CORE_EXPENSE_ITEMS.items():
        target = 155 if cat in ("AN_UONG", "DI_CHUYEN", "MUA_SAM", "HOA_DON") else 125
        cnt, tries = 0, 0
        while cnt < target and tries < target * 12:
            tries += 1
            s = _sample_expense_utterance(cat, items, rng, include_payment=True, drop_accent_prob=0.14)
            if add_core(s, "LOG_EXPENSE", cat):
                cnt += 1

    cnt, tries = 0, 0
    while cnt < 260 and tries < 3000:
        tries += 1
        tpl = rng.choice(CORE_INCOME_TEMPLATES)
        amt = rng.choice(LARGE_AMOUNTS if rng.random() < 0.7 else MEDIUM_AMOUNTS)
        prefix = rng.choice(["", "", "hôm nay", "sáng nay", "hôm qua", "vừa", "tháng này"])
        s = maybe_casual(f"{prefix} {tpl.format(amt=amt)}", rng, drop_accent_prob=0.14)
        if add_core(s, "LOG_INCOME", "THU_NHAP"):
            cnt += 1

    for cat, terms in CORE_CATEGORY_QUERY_TERMS.items():
        cnt, tries = 0, 0
        while cnt < 35 and tries < 600:
            tries += 1
            s = maybe_casual(
                rng.choice(CORE_QUERY_TEMPLATES).format(time=rng.choice(QUERY_TIME_PHRASES), cat=rng.choice(terms)),
                rng,
                drop_accent_prob=0.14,
            )
            if add_core(s, "QUERY_SUMMARY", cat):
                cnt += 1

    cnt, tries = 0, 0
    while cnt < 95 and tries < 1000:
        tries += 1
        raw = rng.choice(GENERAL_QUERY_TEMPLATES).format(time=rng.choice(QUERY_TIME_PHRASES))
        cat = "THU_NHAP" if "thu nhập" in raw.lower() else "KHAC"
        if add_core(maybe_casual(raw, rng, drop_accent_prob=0.14), "QUERY_SUMMARY", cat):
            cnt += 1

    adv_pre = ["", "", "nhờ finmate ", "bạn ơi ", "trợ lý ơi ", "giúp mình "]
    adv_suf = ["", "", " nhé", " giúp mình với", " nha"]
    cnt, tries = 0, 0
    while cnt < 220 and tries < 2500:
        tries += 1
        amt = rng.choice(["500k", "800k", "1tr", "1tr5", "2tr"])
        raw = f"{rng.choice(adv_pre)}{rng.choice(CORE_ADVICE_TEMPLATES).format(amt=amt)}{rng.choice(adv_suf)}"
        cat = "AN_UONG" if "ăn uống" in raw.lower() else ("MUA_SAM" if "mua sắm" in raw.lower() else "KHAC")
        if add_core(maybe_casual(raw, rng, drop_accent_prob=0.14), "ADVICE_REQUEST", cat):
            cnt += 1

    # Stratified split of core_rows -> 82% train_labeled, 18% val_labeled
    buckets: Dict[Tuple[str, str], List[Tuple[str, str, str]]] = {}
    for row in core_rows:
        buckets.setdefault((row[1], row[2]), []).append(row)
    train_labeled, val_labeled = [], []
    for _, group in buckets.items():
        rng.shuffle(group)
        cut = max(1, int(len(group) * 0.82))
        train_labeled.extend(group[:cut])
        val_labeled.extend(group[cut:])
    rng.shuffle(train_labeled)
    rng.shuffle(val_labeled)

    # 2) Build Hard Unseen Generalization Test Set (~650 sentences)
    # Uses EXTENDED_EXPENSE_ITEMS / EXTENDED_INCOME / EXTENDED_QUERY / EXTENDED_ADVICE
    # so zero phrasing overlaps with train_labeled!
    test_seen = set()
    test_hard: List[Tuple[str, str, str]] = []

    def add_test(text: str, intent: str, category: str) -> bool:
        norm = normalize_for_model(text)
        if text and norm not in test_seen and (norm, intent, category) not in core_seen:
            test_seen.add(norm)
            test_hard.append((text, intent, category))
            return True
        return False

    for cat, items in EXTENDED_EXPENSE_ITEMS.items():
        target = 48
        cnt, tries = 0, 0
        while cnt < target and tries < target * 12:
            tries += 1
            s = _sample_expense_utterance(cat, items, rng, include_payment=True, drop_accent_prob=0.25)
            if add_test(s, "LOG_EXPENSE", cat):
                cnt += 1

    cnt, tries = 0, 0
    while cnt < 85 and tries < 1500:
        tries += 1
        tpl = rng.choice(EXTENDED_INCOME_TEMPLATES)
        amt = rng.choice(LARGE_AMOUNTS if rng.random() < 0.7 else MEDIUM_AMOUNTS)
        prefix = rng.choice(["", "hôm nay", "vừa", "sáng nay", "mới", "tháng này"])
        s = maybe_casual(f"{prefix} {tpl.format(amt=amt)}", rng, drop_accent_prob=0.25)
        if add_test(s, "LOG_INCOME", "THU_NHAP"):
            cnt += 1

    for cat, terms in EXTENDED_CATEGORY_QUERY_TERMS.items():
        cnt, tries = 0, 0
        while cnt < 12 and tries < 400:
            tries += 1
            s = maybe_casual(
                rng.choice(EXTENDED_QUERY_TEMPLATES).format(time=rng.choice(QUERY_TIME_PHRASES), cat=rng.choice(terms)),
                rng,
                drop_accent_prob=0.22,
            )
            if add_test(s, "QUERY_SUMMARY", cat):
                cnt += 1

    cnt, tries = 0, 0
    while cnt < 75 and tries < 1500:
        tries += 1
        amt = rng.choice(["600k", "800k", "1tr2", "2tr5", "3 triệu"])
        raw = f"{rng.choice(adv_pre)}{rng.choice(EXTENDED_ADVICE_TEMPLATES).format(amt=amt)}{rng.choice(adv_suf)}"
        cat = "AN_UONG" if "ăn uống" in raw.lower() else ("MUA_SAM" if "mua sắm" in raw.lower() else "KHAC")
        if add_test(maybe_casual(raw, rng, drop_accent_prob=0.22), "ADVICE_REQUEST", cat):
            cnt += 1

    rng.shuffle(test_hard)

    # 3) Build Large Unlabeled Transfer Set (20,000 sentences, strictly disjoint from test_hard!)
    # Combines both core & extended Vietnamese vocabulary + extra modifiers/wallets/slang
    all_expense_pools: Dict[str, List[str]] = {
        cat: CORE_EXPENSE_ITEMS[cat] + EXTENDED_EXPENSE_ITEMS[cat]
        for cat in CORE_EXPENSE_ITEMS
    }
    all_income_tpls = CORE_INCOME_TEMPLATES + EXTENDED_INCOME_TEMPLATES
    all_query_tpls = CORE_QUERY_TEMPLATES + EXTENDED_QUERY_TEMPLATES
    all_query_terms: Dict[str, List[str]] = {
        cat: CORE_CATEGORY_QUERY_TERMS[cat] + EXTENDED_CATEGORY_QUERY_TERMS[cat]
        for cat in CORE_CATEGORY_QUERY_TERMS
    }
    all_advice_tpls = CORE_ADVICE_TEMPLATES + EXTENDED_ADVICE_TEMPLATES

    extra_companions = [
        "", "", "", "", "với bạn", "cùng đồng nghiệp", "cho gia đình",
        "ở quận 1", "gần công ty", "gần trường", "cuối tuần", "buổi sáng", "buổi tối",
    ]

    unlabeled_seen = set()
    unlabeled: List[str] = []

    def add_unlabeled(text: str) -> bool:
        clean = re.sub(r"\s+", " ", text).strip()
        norm = normalize_for_model(clean)
        # Ensure zero leakage with test_hard!
        if clean and norm not in test_seen and clean.lower() not in unlabeled_seen:
            unlabeled_seen.add(clean.lower())
            unlabeled.append(clean)
            return True
        return False

    expense_cats = list(all_expense_pools.keys())
    query_cats = list(all_query_terms.keys())
    tries = 0
    max_tries = num_unlabeled * 8

    while len(unlabeled) < num_unlabeled and tries < max_tries:
        tries += 1
        p = rng.random()
        if p < 0.62:
            cat = rng.choice(expense_cats)
            s = _sample_expense_utterance(cat, all_expense_pools[cat], rng, include_payment=True, drop_accent_prob=0.22)
            comp = rng.choice(extra_companions)
            if comp:
                s = maybe_casual(f"{s} {comp}", rng, drop_accent_prob=0.10)
            add_unlabeled(s)
        elif p < 0.76:
            tpl = rng.choice(all_income_tpls)
            amt = rng.choice(LARGE_AMOUNTS if rng.random() < 0.65 else MEDIUM_AMOUNTS)
            pre = rng.choice(TIME_PREFIXES)
            pay = rng.choice(PAYMENT_TAGS)
            s = maybe_casual(f"{pre} {tpl.format(amt=amt)} {pay}", rng, drop_accent_prob=0.22)
            add_unlabeled(s)
        elif p < 0.90:
            if rng.random() < 0.72:
                cat = rng.choice(query_cats)
                raw = rng.choice(all_query_tpls).format(
                    time=rng.choice(QUERY_TIME_PHRASES),
                    cat=rng.choice(all_query_terms[cat]),
                )
            else:
                raw = rng.choice(GENERAL_QUERY_TEMPLATES).format(time=rng.choice(QUERY_TIME_PHRASES))
            add_unlabeled(maybe_casual(raw, rng, drop_accent_prob=0.20))
        else:
            amt = rng.choice(["400k", "500k", "800k", "1tr", "1tr5", "2tr", "3tr", "5 triệu"])
            raw = f"{rng.choice(adv_pre)}{rng.choice(all_advice_tpls).format(amt=amt)}{rng.choice(adv_suf)}"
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
    out_dir = os.path.join(os.path.dirname(__file__), "data")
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
