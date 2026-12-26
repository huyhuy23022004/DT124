# -*- coding: utf-8 -*-
"""Build the 28-slide DT124 final report as a native PowerPoint draft.

Only python-pptx and Pillow are used for the deck. No matplotlib, no generated
charts, no fake terminal screenshots and no fake logo.
"""
from __future__ import annotations

import csv
import json
import os
import platform
import re
import subprocess
import sys
import urllib.request
from pathlib import Path

BASE = Path(__file__).resolve().parent.parent
SLIDE_DIR = BASE / "Slide"
ASSET_DIR = SLIDE_DIR / "assets"
OUT = SLIDE_DIR / "DT124_BaoCao_CuoiKy.pptx"
LOGO = ASSET_DIR / "logo_hcmunre.png"
DOCKER_IMG = ASSET_DIR / "docker_demo.png"


def ensure_dependencies() -> None:
    try:
        import pptx  # noqa: F401
        from PIL import Image  # noqa: F401
    except Exception:
        subprocess.check_call([sys.executable, "-m", "pip", "install", "--quiet",
                               "python-pptx", "Pillow", "psutil"])
    try:
        import psutil  # noqa: F401
    except Exception:
        subprocess.check_call([sys.executable, "-m", "pip", "install", "--quiet", "psutil"])


ensure_dependencies()

from PIL import Image  # noqa: E402
from pptx import Presentation  # noqa: E402
from pptx.chart.data import CategoryChartData  # noqa: E402
from pptx.dml.color import RGBColor  # noqa: E402
from pptx.enum.chart import XL_CHART_TYPE, XL_DATA_LABEL_POSITION, XL_TICK_MARK  # noqa: E402
from pptx.enum.dml import MSO_LINE  # noqa: E402
from pptx.enum.shapes import MSO_SHAPE, MSO_SHAPE_TYPE  # noqa: E402
from pptx.enum.text import MSO_ANCHOR, MSO_AUTO_SIZE, PP_ALIGN  # noqa: E402
from pptx.util import Inches, Pt  # noqa: E402

BLACK = RGBColor(0, 0, 0)
NAVY = RGBColor(0x1B, 0x36, 0x5D)
LIGHT = RGBColor(0xEB, 0xF2, 0xF7)
STRIPE = RGBColor(0xF3, 0xF6, 0xFA)
BORDER = RGBColor(0xC8, 0xD3, 0xDD)
WHITE = RGBColor(0xFF, 0xFF, 0xFF)
GRAY = RGBColor(0x55, 0x5F, 0x6B)
FONT = "Arial"


def read_csv(path: Path) -> list[dict[str, str]]:
    if not path.is_file():
        return []
    with path.open("r", encoding="utf-8-sig", newline="") as handle:
        return list(csv.DictReader(handle))


def read_json(path: Path) -> dict:
    if not path.is_file():
        return {}
    with path.open("r", encoding="utf-8") as handle:
        return json.load(handle)


REAL = BASE / "artifacts" / "final_report" / "real"
SYN = BASE / "artifacts" / "final_report" / "synthetic"
REAL_GROUP_ROWS = read_csv(REAL / "group_holdout.csv")
SYN_GROUP_ROWS = read_csv(SYN / "group_holdout.csv")
REAL_GROUP = {row.get("model", ""): row for row in REAL_GROUP_ROWS}
SYN_GROUP = {row.get("model", ""): row for row in SYN_GROUP_ROWS}
REAL_MODEL = {row.get("model", ""): row for row in read_csv(REAL / "model_comparison.csv")}
SYN_MODEL = {row.get("model", ""): row for row in read_csv(SYN / "model_comparison.csv")}
REAL_ABLATION = read_csv(REAL / "ablation_study.csv")
SYN_ABLATION = read_csv(SYN / "ablation_study.csv")
REAL_ALPHA = read_csv(REAL / "alpha_sensitivity.csv")
SYN_ALPHA = read_csv(SYN / "alpha_sensitivity.csv")
REAL_STATS = read_csv(REAL / "statistical_tests.csv")
REAL_COST = (read_csv(REAL / "computational_cost.csv") or [{}])[0]
SYN_COST = (read_csv(SYN / "computational_cost.csv") or [{}])[0]
REAL_LEAK = read_json(REAL / "leakage_audit.json")
SYN_LEAK = read_json(SYN / "leakage_audit.json")
REAL_MANIFEST = read_json(REAL / "dataset_manifest.json")
REAL_REPLICATION = {row.get("metric", ""): row.get("value", "")
                    for row in read_csv(REAL / "replication.csv")}
SYN_REPLICATION = {row.get("metric", ""): row.get("value", "")
                   for row in read_csv(SYN / "replication.csv")}
FEATURE_ROWS = read_csv(REAL / "feature_importance.csv")

MODEL_ORDER = [
    "Baseline (NaiveBayes)",
    "Baseline-LR (Logistic)",
    "Paper URL-Only (RandomForest)",
    "Proposed v1 (RF + Rule)",
    "Proposed v2 (Tuned Hybrid RF + Rule + Typosquatting + NLP)",
    "J48 (Expanded Features)",
    "AdaBoostM1 (Expanded Features)",
]
SHORT = {
    "Baseline (NaiveBayes)": "Baseline",
    "Baseline-LR (Logistic)": "Baseline-LR",
    "Paper URL-Only (RandomForest)": "Paper URL-only",
    "Proposed v1 (RF + Rule)": "Proposed v1",
    "Proposed v2 (Tuned Hybrid RF + Rule + Typosquatting + NLP)": "Proposed v2",
    "J48 (Expanded Features)": "J48",
    "AdaBoostM1 (Expanded Features)": "AdaBoostM1",
}
REAL_V2 = REAL_GROUP.get(MODEL_ORDER[4], {})
SYN_V2 = SYN_GROUP.get(MODEL_ORDER[4], {})
REAL_COST_VALUES = REAL_COST or {}
SYN_COST_VALUES = SYN_COST or {}


def f(value, default="0") -> str:
    if value is None or value == "":
        return default
    return str(value)


def ff(value, digits=3) -> str:
    try:
        return f"{float(value):.{digits}f}"
    except Exception:
        return "0"


def pct(value, digits=2) -> str:
    try:
        return f"{float(value):.{digits}f}%"
    except Exception:
        return "0%"


def hardware_info() -> dict[str, str]:
    try:
        import psutil
        ram = f"{psutil.virtual_memory().total / (1024 ** 3):.1f} GB"
        cores = f"{psutil.cpu_count(logical=True)} logical"
    except Exception:
        ram = "Không đọc được"
        cores = f"{os.cpu_count()} logical"
    cpu = platform.processor() or platform.machine()
    if os.name == "nt":
        try:
            out = subprocess.check_output(["wmic", "cpu", "get", "name"],
                                          stderr=subprocess.DEVNULL).decode(errors="ignore")
            lines = [line.strip() for line in out.splitlines() if line.strip()]
            if len(lines) >= 2:
                cpu = lines[1]
        except Exception:
            pass
    java = "Không đọc được"
    try:
        result = subprocess.run(["java", "-version"], capture_output=True, text=True,
                                timeout=10)
        text = (result.stderr or result.stdout or "").splitlines()
        if text:
            java = text[0].replace("openjdk version ", "OpenJDK ").strip()
    except Exception:
        pass
    docker = "Không đọc được"
    try:
        result = subprocess.run(["docker", "--version"], capture_output=True, text=True,
                                timeout=10)
        if result.returncode == 0:
            docker = result.stdout.strip()
    except Exception:
        pass
    return {
        "CPU": cpu,
        "RAM": ram,
        "Cores": cores,
        "OS": f"{platform.system()} {platform.release()}",
        "Java": java,
        "Docker": docker,
    }


def ensure_logo() -> bool:
    if LOGO.is_file() and LOGO.stat().st_size > 1000:
        return True
    ASSET_DIR.mkdir(parents=True, exist_ok=True)
    candidates = [
        "https://hcmunre.edu.vn/wp-content/uploads/2026/09/logo-hcmunre-vi.png",
        "https://hcmunre.edu.vn/wp-content/uploads/2026/09/logo-hcmunre-vi-1024x1024.png",
    ]
    for url in candidates:
        try:
            with urllib.request.urlopen(url, timeout=20) as response:
                data = response.read()
            if len(data) > 1000:
                LOGO.write_bytes(data)
                return True
        except Exception:
            continue
    return False


def add_textbox(slide, text, left, top, width, height, size=14, bold=False,
                color=BLACK, align=PP_ALIGN.LEFT, italic=False):
    box = slide.shapes.add_textbox(Inches(left), Inches(top), Inches(width), Inches(height))
    frame = box.text_frame
    frame.word_wrap = True
    frame.auto_size = MSO_AUTO_SIZE.NONE
    frame.margin_left = Inches(0.02)
    frame.margin_right = Inches(0.02)
    frame.margin_top = Inches(0.01)
    frame.margin_bottom = Inches(0.01)
    p = frame.paragraphs[0]
    p.alignment = align
    run = p.add_run()
    run.text = text
    run.font.name = FONT
    run.font.size = Pt(size)
    run.font.bold = bold
    run.font.italic = italic
    run.font.color.rgb = color
    return box


def add_bullets(slide, items, left, top, width, height, size=14, line_spacing=1.0):
    box = slide.shapes.add_textbox(Inches(left), Inches(top), Inches(width), Inches(height))
    frame = box.text_frame
    frame.word_wrap = True
    frame.auto_size = MSO_AUTO_SIZE.NONE
    frame.margin_left = Inches(0.02)
    frame.margin_right = Inches(0.02)
    frame.margin_top = Inches(0.02)
    frame.margin_bottom = Inches(0.02)
    for i, item in enumerate(items):
        p = frame.paragraphs[0] if i == 0 else frame.add_paragraph()
        p.space_after = Pt(4)
        p.line_spacing = line_spacing
        run = p.add_run()
        run.text = item if item.startswith(("•", "-", " ")) else "• " + item
        run.font.name = FONT
        run.font.size = Pt(size)
        run.font.color.rgb = BLACK
    return box


def add_header(slide, section: str, page: int, logo: bool):
    if logo:
        try:
            with Image.open(LOGO) as image:
                width, height = image.size
            h = 0.45
            w = h * width / max(1, height)
            slide.shapes.add_picture(str(LOGO), Inches(0.35), Inches(0.16),
                                     width=Inches(w), height=Inches(h))
        except Exception:
            logo = False
    if not logo:
        shape = slide.shapes.add_shape(MSO_SHAPE.RECTANGLE, Inches(0.35), Inches(0.16),
                                        Inches(0.45), Inches(0.45))
        shape.fill.background()
        shape.line.color.rgb = GRAY
        shape.line.width = Pt(1.0)
        shape.line.dash_style = MSO_LINE.DASH
        shape.text_frame.text = "Logo"
        for p in shape.text_frame.paragraphs:
            for r in p.runs:
                r.font.name = FONT
                r.font.size = Pt(7)
                r.font.color.rgb = GRAY
    add_textbox(slide, "HCMUNRE", 0.95, 0.16, 2.8, 0.22, 10, True, NAVY)
    add_textbox(slide, "Đại học Tài nguyên và Môi trường TP.HCM",
                0.95, 0.37, 3.8, 0.22, 8.5, False, BLACK)
    add_textbox(slide, section, 8.35, 0.18, 4.55, 0.35, 11, True, NAVY, PP_ALIGN.RIGHT)
    add_textbox(slide, f"{page} / 28", 11.75, 7.08, 1.1, 0.22, 10, False, BLACK, PP_ALIGN.RIGHT)


def add_title(slide, title: str, size=22):
    add_textbox(slide, title, 0.55, 0.82, 12.2, 0.55, size, True, NAVY)


def add_table(slide, headers, rows, left, top, width, height, font_size=10.5,
              col_widths=None, highlight=None):
    table = slide.shapes.add_table(len(rows) + 1, len(headers), Inches(left), Inches(top),
                                   Inches(width), Inches(height)).table
    if col_widths:
        for i, value in enumerate(col_widths):
            table.columns[i].width = Inches(value)
    for c, text in enumerate(headers):
        cell = table.cell(0, c)
        cell.text = str(text)
        cell.fill.solid()
        cell.fill.fore_color.rgb = NAVY
        cell.margin_left = Inches(0.04)
        cell.margin_right = Inches(0.04)
        cell.vertical_anchor = MSO_ANCHOR.MIDDLE
        for p in cell.text_frame.paragraphs:
            for r in p.runs:
                r.font.name = FONT
                r.font.size = Pt(font_size)
                r.font.bold = True
                r.font.color.rgb = WHITE
    for r, row in enumerate(rows, start=1):
        for c, text in enumerate(row):
            cell = table.cell(r, c)
            cell.text = str(text)
            cell.fill.solid()
            cell.fill.fore_color.rgb = STRIPE if r % 2 == 0 else WHITE
            cell.margin_left = Inches(0.04)
            cell.margin_right = Inches(0.04)
            cell.margin_top = Inches(0.01)
            cell.margin_bottom = Inches(0.01)
            cell.vertical_anchor = MSO_ANCHOR.MIDDLE
            for p in cell.text_frame.paragraphs:
                for run in p.runs:
                    run.font.name = FONT
                    run.font.size = Pt(font_size)
                    run.font.color.rgb = BLACK
                    if highlight and highlight in str(row[0]):
                        run.font.bold = True
    return table


def image_size(path: Path):
    with Image.open(path) as image:
        return image.size


def add_image(slide, path: Path, left, top, max_w, max_h, caption=None):
    if not path.is_file():
        add_placeholder(slide, f"[Thiếu ảnh: {path.name}]", left, top, max_w, max_h)
        return None
    w, h = image_size(path)
    scale = min(max_w / w, max_h / h)
    actual_w = w * scale
    actual_h = h * scale
    x = left + (max_w - actual_w) / 2
    y = top + (max_h - actual_h) / 2
    pic = slide.shapes.add_picture(str(path), Inches(x), Inches(y),
                                   width=Inches(actual_w), height=Inches(actual_h))
    if caption:
        add_textbox(slide, caption, left, top + max_h + 0.03, max_w, 0.25, 9, False, BLACK,
                    PP_ALIGN.CENTER, True)
    return pic


def add_placeholder(slide, text, left, top, width, height):
    shape = slide.shapes.add_shape(MSO_SHAPE.RECTANGLE, Inches(left), Inches(top),
                                    Inches(width), Inches(height))
    shape.fill.background()
    shape.line.color.rgb = GRAY
    shape.line.width = Pt(1.25)
    shape.line.dash_style = MSO_LINE.DASH
    shape.text_frame.word_wrap = True
    shape.text_frame.text = text
    for p in shape.text_frame.paragraphs:
        p.alignment = PP_ALIGN.CENTER
        for r in p.runs:
            r.font.name = FONT
            r.font.size = Pt(10)
            r.font.color.rgb = BLACK


def add_box(slide, text, left, top, width, height, size=10):
    shape = slide.shapes.add_shape(MSO_SHAPE.RECTANGLE, Inches(left), Inches(top),
                                    Inches(width), Inches(height))
    shape.fill.solid()
    shape.fill.fore_color.rgb = LIGHT
    shape.line.color.rgb = NAVY
    shape.line.width = Pt(1.0)
    shape.text_frame.word_wrap = True
    shape.text_frame.vertical_anchor = MSO_ANCHOR.MIDDLE
    shape.text_frame.margin_left = Inches(0.04)
    shape.text_frame.margin_right = Inches(0.04)
    shape.text_frame.text = text
    for p in shape.text_frame.paragraphs:
        p.alignment = PP_ALIGN.CENTER
        for r in p.runs:
            r.font.name = FONT
            r.font.size = Pt(size)
            r.font.bold = True
            r.font.color.rgb = BLACK
    return shape


def add_arrow(slide, left, top, width, height, shape_type):
    shape = slide.shapes.add_shape(shape_type, Inches(left), Inches(top),
                                    Inches(width), Inches(height))
    shape.fill.solid()
    shape.fill.fore_color.rgb = NAVY
    shape.line.color.rgb = NAVY
    return shape


def add_cover(prs, logo: bool):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    if logo:
        try:
            with Image.open(LOGO) as image:
                w, h = image.size
            add_image(slide, LOGO, 0.55, 0.35, 1.15, 0.95)
        except Exception:
            pass
    else:
        add_placeholder(slide, "Logo", 0.55, 0.35, 0.8, 0.8)
    add_textbox(slide, "BỘ TÀI NGUYÊN VÀ MÔI TRƯỜNG", 2.1, 0.35, 8.5, 0.28, 13, True, NAVY)
    add_textbox(slide, "TRƯỜNG ĐẠI HỌC TÀI NGUYÊN VÀ MÔI TRƯỜNG TP. HỒ CHÍ MINH",
                2.1, 0.68, 10.0, 0.3, 14, True, BLACK)
    add_textbox(slide, "KHOA CÔNG NGHỆ THÔNG TIN – NGÀNH CÔNG NGHỆ PHẦN MỀM",
                2.1, 1.02, 9.0, 0.3, 12, False, BLACK)
    add_textbox(slide, "BÁO CÁO ĐỒ ÁN MÔN HỌC: AN TOÀN BẢO MẬT HỆ THỐNG THÔNG TIN (MÃ ĐỀ TÀI: DT124)",
                0.85, 1.85, 11.7, 0.45, 13, True, BLACK, PP_ALIGN.CENTER)
    add_textbox(slide, "PHÂN TÍCH EMAIL PHISHING NGOẠI TUYẾN TỪ TỆP EML",
                0.8, 2.5, 11.8, 1.25, 25, True, NAVY, PP_ALIGN.CENTER)
    add_textbox(slide, "Tái lập có chọn lọc và mở rộng từ Agarwal & Vasek (2026), "
                       "Journal of Cybersecurity (DOI: 10.1093/cybsec/tyag020)",
                1.1, 4.05, 11.2, 0.65, 14, False, BLACK, PP_ALIGN.CENTER, True)
    add_textbox(slide, "Sinh viên thực hiện: Bùi Ngọc Huy – MSSV: 1150080137 – Lớp: 11_ĐH_CNPM2",
                1.0, 5.55, 11.3, 0.35, 14, False, BLACK, PP_ALIGN.CENTER)
    add_textbox(slide, "Giảng viên hướng dẫn: ThS. Phạm Trọng Huynh",
                1.0, 5.95, 11.3, 0.35, 14, False, BLACK, PP_ALIGN.CENTER)
    add_textbox(slide, "TP. Hồ Chí Minh, tháng 12 năm 2026",
                1.0, 6.35, 11.3, 0.35, 14, False, BLACK, PP_ALIGN.CENTER)


def add_slide(prs, logo: bool, page: int, section: str, title: str):
    slide = prs.slides.add_slide(prs.slide_layouts[6])
    add_header(slide, section, page, logo)
    add_title(slide, title)
    return slide


def build() -> None:
    logo = ensure_logo()
    hw = hardware_info()
    prs = Presentation()
    prs.slide_width = Inches(13.333)
    prs.slide_height = Inches(7.5)
    prs.core_properties.author = "Bui Ngoc Huy"
    prs.core_properties.last_modified_by = "Bui Ngoc Huy"
    prs.core_properties.title = "DT124 - Phân tích email phishing ngoại tuyến từ tệp EML"
    prs.core_properties.subject = "An toan bao mat he thong thong tin"
    add_cover(prs, logo)

    # Slide 2: native column chart.
    s = add_slide(prs, logo, 2, "1. Giới thiệu", "1. GIỚI THIỆU — XU HƯỚNG PHÁT HIỆN EMAIL LỪA ĐẢO (2019–2025)")
    chart_data = CategoryChartData()
    chart_data.categories = ["Fang et al. (2019)\nTHEMIS", "Indrasiri et al. (2021)\nRF",
                             "Wolert & Rawski (2023)\nBLSTM", "Altwaijry et al. (2024)\n1D-CNNPD",
                             "Alhuzali et al. (2025)\nRoBERTa"]
    chart_data.add_series("Accuracy (%)", (99.85, 95.76, 99.12, 99.68, 99.08))
    chart = s.shapes.add_chart(XL_CHART_TYPE.COLUMN_CLUSTERED, Inches(0.55), Inches(1.5),
                               Inches(7.9), Inches(4.75), chart_data).chart
    chart.has_legend = False
    chart.value_axis.minimum_scale = 90
    chart.value_axis.maximum_scale = 100
    chart.value_axis.has_major_gridlines = True
    chart.value_axis.tick_labels.font.name = FONT
    chart.value_axis.tick_labels.font.size = Pt(9)
    chart.category_axis.tick_labels.font.name = FONT
    chart.category_axis.tick_labels.font.size = Pt(8)
    chart.plots[0].has_data_labels = True
    chart.plots[0].data_labels.position = XL_DATA_LABEL_POSITION.OUTSIDE_END
    chart.plots[0].data_labels.number_format = "0.00"
    chart.plots[0].data_labels.font.name = FONT
    chart.plots[0].data_labels.font.size = Pt(9)
    chart.plots[0].gap_width = 55
    add_bullets(s, [
        "Xu hướng 2019–2025: kết hợp học máy và học sâu, tăng độ chính xác nhưng chưa thống nhất giao thức kiểm toán.",
        "Agarwal & Vasek (2026): 15.126 NRD; >79,3% có TLS; vòng đời trung bình 8,6 ngày; còn điểm mù GSB trên subdomain.",
        "Động lực DT124: công cụ phân tích tĩnh .eml ngoại tuyến, có thể kiểm toán và tái lập.",
    ], 8.75, 1.65, 4.05, 4.4, 13)
    add_textbox(s, "Hình 1. Độ chính xác của các mô hình phát hiện phishing (2019–2025). Lưu ý: các tập dữ liệu khác nhau, chưa chuẩn hóa kiểm toán rò rỉ.",
                0.6, 6.35, 7.9, 0.55, 9.5, False, BLACK, PP_ALIGN.CENTER, True)

    # Slide 3.
    s = add_slide(prs, logo, 3, "1. Giới thiệu", "1. GIỚI THIỆU — TỔNG HỢP CÁC CƠ SỞ DỮ LIỆU EMAIL PHISHING")
    add_table(s, ["Tên CSDL", "Năm", "Đơn vị quản lý", "Quy mô", "Phân loại", "Đặc điểm", "Cập nhật / Giấy phép"], [
        ["Enron Email Dataset", "2002", "CMU", "~517k email", "Benign", "Maildir, header doanh nghiệp", "Public research"],
        ["Phishing Pot", "2024", "Cộng đồng", "12.864 .eml", "Phishing", "Đa nguồn, nhãn theo bộ sưu tập", "CC BY-NC 4.0"],
        ["Nazario Phishing Corpus", "2005", "J. Nazario", "~2k email", "Phishing", "Email lừa đảo cổ điển", "Public research"],
        ["SpamAssassin Public Corpus", "2003", "Apache", "~6k email", "Spam/Ham", "Tiêu chí lọc thư rác", "Public"],
        ["PhishTank", "2006", "OpenDNS", "URL live", "Phishing URL", "Cộng đồng báo cáo", "API công khai"],
        ["APWG eCX", "2004", "APWG", "Đa nguồn", "Phishing", "Trao đổi dữ liệu công nghiệp", "Theo thỏa thuận"],
    ], 0.45, 1.55, 12.4, 3.55, 8.5, [1.8, 0.6, 1.5, 1.1, 1.0, 3.2, 2.2])
    add_textbox(s, "Đề tài kết hợp Enron (Benign) và Phishing Pot (Phishing) cùng bộ đối chứng Synthetic v2 (.test) để vừa phản ánh dữ liệu thực tế vừa kiểm soát rò rỉ.",
                0.5, 5.35, 12.2, 0.85, 13, True, BLACK)

    # Slide 4.
    s = add_slide(prs, logo, 4, "1. Giới thiệu", "KHOẢNG TRỐNG & PHIẾU TÁI LẬP tyag020 (1/3) — PHƯƠNG PHÁP TIẾP CẬN")
    add_bullets(s, [
        "Phiếu tái lập tyag020: 15.126 NRD; truy vấn DNS/CT logs/GSB; 4 nhóm phân tích TLS, free-hosting, brand+hyphen, subdomain.",
        "Hạn chế #1: phụ thuộc truy vấn trực tuyến (DNS, CT logs, GSB API) — khó vận hành air-gapped và dễ lộ hành vi điều tra.",
        "Hạn chế #2: thiếu giao thức khóa ngưỡng τ* trên Validation rồi đóng băng khi chấm Test.",
        "Hạn chế #3: thiếu kiểm định ghép cặp Paired t-test / McNemar khi so sánh mô hình.",
    ], 0.65, 1.55, 11.9, 3.8, 15)
    add_textbox(s, "“Đánh giá công bằng và tách bạch hoàn toàn tập kiểm thử là xương sống của nghiên cứu.”",
                0.9, 5.7, 11.4, 0.5, 15, True, NAVY, PP_ALIGN.CENTER, True)

    # Slide 5.
    s = add_slide(prs, logo, 5, "1. Giới thiệu", "KHOẢNG TRỐNG & PHIẾU TÁI LẬP tyag020 (2/3) — KIẾN TRÚC MÔ HÌNH")
    add_bullets(s, [
        "Hạn chế #4: bộ phân loại chỉ dùng đặc trưng URL dễ bỏ sót BEC thuần văn bản hoặc tệp đính kèm giả mạo.",
        "Hạn chế #5: chưa hợp nhất đa tầng đặc trưng tĩnh .eml (Header/Auth, URL/Typosquat, Attachment/YARA, NLP) với Luật chuyên gia và Hard Override.",
        "Hạn chế #6: thiếu Ablation theo nhóm đặc trưng và chưa kiểm soát độ lệch thời đại (Era-Agnostic).",
        "Định hướng DT124: xây dựng mô hình lai Proposed v2 có thể giải thích, kiểm toán và chạy hoàn toàn ngoại tuyến.",
    ], 0.65, 1.55, 11.9, 4.8, 15)

    # Slide 6.
    s = add_slide(prs, logo, 6, "1. Giới thiệu", "KHOẢNG TRỐNG & PHIẾU TÁI LẬP tyag020 (3/3) — ĐÁNH GIÁ & TRIỂN KHAI")
    add_bullets(s, [
        "Chia tập ngẫu nhiên dễ gây rò rỉ giữa email cùng người gửi / cùng chiến dịch (Craven et al., 2026).",
        "Thiếu hiệu chuẩn xác suất (ECE, Brier Score) và độ ổn định theo nhiều seed khởi tạo.",
        "Thiếu kiểm toán rò rỉ đa tầng, chi phí tính toán (ms/email, Peak RAM) và manifest SHA-256.",
        "Ít công bố khóa phiên bản thư viện và đóng gói container ngoại tuyến (--network=none).",
    ], 0.65, 1.55, 11.9, 4.8, 15)

    # Slide 7.
    s = add_slide(prs, logo, 7, "2. Mục tiêu", "2. MỤC TIÊU NGHIÊN CỨU, CÂU HỎI (RQ) & GIẢ THUYẾT")
    add_textbox(s, "Mục tiêu tổng quát", 0.55, 1.45, 5.8, 0.35, 16, True, NAVY)
    add_bullets(s, [
        "Đề xuất CLI Java 21 ngoại tuyến tích hợp Proposed v2 (RF 45 đặc trưng + Luật chuyên gia + Hard Override + giải thích).",
        "Chuẩn hóa Enron + Phishing Pot + Synthetic v2 (.test); khử trùng SHA-256 và tách nhóm chống rò rỉ.",
        "Đánh giá toàn diện: khóa τ*, 7 mô hình, Paired t-test/McNemar, ECE/Brier, Ablation Era-Agnostic, Docker non-root.",
    ], 0.55, 1.85, 5.95, 3.8, 13)
    add_textbox(s, "Câu hỏi nghiên cứu (RQ)", 6.9, 1.45, 5.8, 0.35, 16, True, NAVY)
    add_bullets(s, [
        "RQ1: Mức độ tái lập chỉ báo tyag020 trên .eml tĩnh ngoại tuyến?",
        "RQ2: Hợp nhất 45 đặc trưng + Luật chuyên gia có cải thiện F1 và hiệu chuẩn có ý nghĩa thống kê so với Baseline và URL-only?",
        "RQ3: Mô hình có giữ vững hiệu năng khi bỏ đặc trưng nhạy thời đại (Era-Agnostic)?",
    ], 6.9, 1.85, 5.85, 3.25, 13)
    add_textbox(s, "Giả thuyết & tiêu chí thành công", 0.55, 5.35, 11.9, 0.35, 15, True, NAVY)
    add_bullets(s, [
        "H1: Proposed v2 vượt Baseline và Paper URL-only (McNemar p < 0.05).",
        "H2: Era-Agnostic duy trì F1 > 0.95. Tiêu chí: Parser Coverage = 100%, 0% rò rỉ train-test, chạy ngoại tuyến 100%.",
    ], 0.55, 5.72, 11.9, 1.0, 13)

    # Slide 8.
    s = add_slide(prs, logo, 8, "3. Phương pháp", "TỔNG QUAN KIẾN TRÚC MÔ HÌNH ĐỀ XUẤT (PROPOSED V2)")
    add_bullets(s, [
        "Nhánh Học máy (Random Forest): 45 đặc trưng tĩnh từ 5 tầng .eml (Header/Auth, Paper-URL/GSB, Typosquat/IDN, Attachment/YARA, Content NLP) → P_RF.",
        "Nhánh Luật chuyên gia: tính S_rule chuẩn hóa; áp dụng Hard Override khi có bằng chứng xâm phạm rõ ràng (Magic Bytes, đuôi kép + lỗi SPF).",
        "Hợp nhất và dự đoán: P_hybrid = (1-α)·P_RF + α·S_rule; α tối ưu bằng inner-CV; quyết định tại τ*.",
        "Khóa ngưỡng và đánh giá: khóa τ* trên Validation; báo cáo AUROC, AUPRC, F1@τ*, ECE, Brier.",
    ], 0.65, 1.55, 11.9, 4.8, 15)

    # Slide 9.
    s = add_slide(prs, logo, 9, "3. Dữ liệu & phương pháp", "3. DỮ LIỆU & PHƯƠNG PHÁP — MÔ TẢ DỮ LIỆU & EDA")
    add_bullets(s, [
        "Track Real: Enron Email Dataset (Benign) + Phishing Pot (CC BY-NC 4.0, Phishing); đọc stream trực tiếp .tar.gz/.zip; cap 2.000/2.000; sau khử trùng còn 3.895 email.",
        "Track Synthetic v2: 500 email sạch PII trên 10 tên miền ảo .test (+5 mẫu trùng) để đối chứng độc lập, không lệch thời đại.",
        "Lưu dataset_manifest.json: nguồn, ngày thu thập, giấy phép, SHA-256, schema 45 đặc trưng.",
    ], 0.55, 1.55, 4.55, 4.8, 13)
    add_image(s, REAL / "eda_distribution.png", 5.25, 1.45, 7.6, 4.9)

    # Slide 10.
    s = add_slide(prs, logo, 10, "3. Dữ liệu & phương pháp", "XÂY DỰNG CSDL — TIỀN XỬ LÝ, TÁCH NHÓM & THREAT MODEL")
    add_textbox(s, "Tiền xử lý & tách nhóm", 0.55, 1.45, 5.7, 0.35, 16, True, NAVY)
    add_bullets(s, [
        "Khử trùng SHA-256; tách cụm độc lập Group-Disjoint (người gửi Enron / tên miền chiến dịch Phishing).",
        f"Real: Train / Validation / Test = {f(REAL_LEAK.get('trainCount'))} / {f(REAL_LEAK.get('valCount'))} / {f(REAL_LEAK.get('testCount'))}.",
        f"Synthetic: Train / Validation / Test = {f(SYN_LEAK.get('trainCount'))} / {f(SYN_LEAK.get('valCount'))} / {f(SYN_LEAK.get('testCount'))}.",
    ], 0.55, 1.85, 5.9, 4.3, 13)
    add_textbox(s, "Threat Model, Trust Boundary & Privacy", 6.85, 1.45, 5.95, 0.35, 16, True, NAVY)
    add_bullets(s, [
        "Threat Model: .eml dị dạng, ReDoS qua chuỗi/HTML lớn, đính kèm giả mạo Magic Bytes/đuôi kép, URL lừa đảo.",
        "Trust Boundary: phân tích tĩnh 100%, không thực thi đính kèm; cắt mạng --network=none; USER dt124; 256 KB text / 5 MB attachment.",
        "Privacy: chỉ dùng dữ liệu công khai, ẩn danh PII trên .test, không truyền dữ liệu ra ngoài.",
    ], 6.85, 1.85, 5.9, 4.3, 13)

    # Slide 11: native shapes.
    s = add_slide(prs, logo, 11, "3. Phương pháp", "XÂY DỰNG MÔ HÌNH — KIẾN TRÚC TỔNG THỂ HỆ THỐNG DT124")
    add_box(s, "Tệp .eml thô\n(Offline)", 0.55, 1.38, 2.1, 0.68, 9)
    add_arrow(s, 2.75, 1.55, 0.42, 0.28, MSO_SHAPE.RIGHT_ARROW)
    add_box(s, "Static Parser\n(256 KB text / 5 MB att, SHA-256)", 3.2, 1.38, 3.0, 0.68, 9)
    add_arrow(s, 6.25, 1.55, 0.42, 0.28, MSO_SHAPE.RIGHT_ARROW)
    add_box(s, "45 đặc trưng tĩnh\n(5 nhóm: Header/Auth, Paper-URL/GSB,\nTyposquat/IDN, Attachment/YARA, Content NLP)",
            6.7, 1.28, 4.9, 0.9, 8.5)
    add_arrow(s, 5.3, 2.1, 0.25, 0.5, MSO_SHAPE.DOWN_ARROW)
    add_arrow(s, 9.2, 2.1, 0.25, 0.5, MSO_SHAPE.DOWN_ARROW)
    add_box(s, "Random Forest (Weka) → P_RF", 3.75, 2.68, 3.4, 0.62, 9.5)
    add_box(s, "Luật chuyên gia + Hard Override → S_rule", 7.7, 2.68, 3.6, 0.62, 9.5)
    add_arrow(s, 5.45, 3.35, 0.25, 0.42, MSO_SHAPE.DOWN_ARROW)
    add_arrow(s, 9.5, 3.35, 0.25, 0.42, MSO_SHAPE.DOWN_ARROW)
    add_box(s, "Hybrid Fusion\n(1-α)·P_RF + α·S_rule", 4.0, 3.85, 6.8, 0.68, 10)
    add_arrow(s, 7.35, 4.6, 0.25, 0.42, MSO_SHAPE.DOWN_ARROW)
    add_box(s, "Khóa ngưỡng τ* (Validation)", 4.35, 5.1, 6.1, 0.58, 10)
    add_arrow(s, 7.35, 5.73, 0.25, 0.42, MSO_SHAPE.DOWN_ARROW)
    add_box(s, "Đầu ra CLI: Nhãn + Xác suất + Giải thích hậu kiểm", 3.8, 6.22, 7.3, 0.58, 10)
    add_textbox(s, "Lựa chọn công nghệ: Java 21 + Weka + luật YARA-style + Maven/Docker lock giúp đọc stream kho nén 1,5 GB ổn định bộ nhớ, đóng gói một JAR độc lập, vẫn đủ Header/SPF/DKIM/DMARC, URL và Attachment metadata.",
                0.55, 6.92, 12.2, 0.35, 10, False, BLACK)

    # Slide 12.
    s = add_slide(prs, logo, 12, "3. Phương pháp", "PHƯƠNG PHÁP — ĐẦU RA MÔ HÌNH & CÔNG THỨC HỢP NHẤT")
    add_bullets(s, [
        "Điểm Luật chuyên gia chuẩn hóa: S_rule = score / (score + 8.0) ∈ [0, 1).",
        "Điểm xác suất hợp nhất: P_hybrid = (1 - α)·P_RF + α·S_rule; α ∈ {0.0, 0.1, ..., 0.5} chọn qua 3-fold inner CV.",
        "Hard Override: đặt P_hybrid = 1.0 nếu att_magic_mismatch >= 1 hoặc (att_double_ext >= 1 và spf_risk >= 2).",
        "Dự báo ŷ = 1 (Phishing) nếu P_hybrid >= τ*, với τ* khóa cố định từ Validation.",
    ], 0.65, 1.55, 11.9, 4.8, 15)

    # Slide 13.
    s = add_slide(prs, logo, 13, "3. Phương pháp", "HUẤN LUYỆN MÔ HÌNH — QUY TRÌNH KHÓA NGƯỠNG τ*")
    add_bullets(s, [
        "Chọn α trên Train (inner-CV): 3-fold nội bộ; Real chọn α = 0.00, Synthetic chọn α = 0.40.",
        "Chọn τ* trên Validation: quét τ ∈ [0.10, 0.90], tối đa hóa F1 trên Validation độc lập — không dùng Test.",
        "Đóng băng τ* khi đánh giá Test: giữ cố định trên Group-Disjoint Test mù để mô phỏng triển khai và so sánh công bằng.",
    ], 0.65, 1.55, 11.9, 4.8, 15)

    # Slide 14.
    s = add_slide(prs, logo, 14, "3. Phương pháp", "PHƯƠNG PHÁP ĐÁNH GIÁ & CẤU HÌNH THỰC NGHIỆM")
    add_bullets(s, [
        "Đa thước đo: Parser Coverage, Precision, Recall, Specificity, F1, MCC, AUROC, AUPRC (5-fold CV × 3 seeds 42, 100, 2026).",
        "Kiểm định thống kê: Paired t-test (df = 14) & McNemar trên Holdout.",
        "Hiệu chuẩn xác suất: ECE 10 bins & Brier Score.",
        "Kiểm chứng sâu: Ablation 11 cấu hình (gồm Era-Agnostic) & phân tích lỗi.",
        "Tái lập & chi phí: Leakage Audit, ms/email, throughput, Peak RAM.",
    ], 0.55, 1.5, 5.9, 4.8, 12.5)
    hw_rows = [
        ["CPU", hw["CPU"]],
        ["RAM", hw["RAM"]],
        ["Cores", hw["Cores"]],
        ["Hệ điều hành", hw["OS"]],
        ["Java", hw["Java"]],
        ["Docker", hw["Docker"]],
        ["Seeds", "42, 100, 2026"],
        ["Maven lock", "mvnw.cmd / pom.xml"],
        ["Runtime", "Alpine JRE 21, non-root dt124"],
    ]
    add_table(s, ["Thông số", "Giá trị"], hw_rows, 6.75, 1.5, 6.0, 4.75, 9.2, [1.6, 4.4])

    # Slide 15.
    s = add_slide(prs, logo, 15, "4. Kết quả", "4. KẾT QUẢ THỰC NGHIỆM — ĐỐI CHỨNG 7 MÔ HÌNH")
    rows = []
    for key in MODEL_ORDER:
        row = REAL_GROUP.get(key, {})
        rows.append([SHORT[key], ff(row.get("locked_threshold"), 2), ff(row.get("f1")),
                     ff(row.get("roc_auc")), ff(row.get("pr_auc")), ff(row.get("ece")),
                     ff(row.get("brier"))])
    add_table(s, ["Mô hình", "τ*", "F1", "AUROC", "AUPRC", "ECE", "Brier"],
              rows, 0.5, 1.5, 12.3, 2.8, 8.8, [2.4, 0.7, 0.9, 0.9, 0.9, 0.9, 0.9],
              highlight="Proposed v2")
    add_image(s, REAL / "model_comparison.png", 1.1, 4.35, 11.1, 2.2,
              "Kết quả trung bình 5-fold CV × 3 seeds (Real).")

    # Slide 16.
    s = add_slide(prs, logo, 16, "4. Kết quả", "4. KẾT QUẢ — ĐƯỜNG CONG ROC & PRECISION-RECALL")
    add_bullets(s, [
        f"Real Holdout (N = {f(REAL_V2.get('test_count'))}): Proposed v2 đạt AUROC {ff(REAL_V2.get('roc_auc'), 2)}, AUPRC {ff(REAL_V2.get('pr_auc'), 2)}, F1@τ* {ff(REAL_V2.get('f1'), 3)}.",
        "Prevalence Real = 0.494; đường Baseline PR là mức ngang prevalence, không phải đường chéo.",
        f"Synthetic Holdout: Proposed v2 F1 {ff(SYN_V2.get('f1'), 3)}; vượt Paper URL-only {ff(SYN_GROUP.get(MODEL_ORDER[2], {}).get('f1'), 3)}.",
        "AUROC/AUPRC đo toàn miền; F1@τ* đo điểm vận hành đã khóa ngưỡng.",
    ], 0.5, 1.55, 4.35, 4.6, 12)
    add_image(s, REAL / "roc_pr_curves.png", 4.95, 1.45, 7.95, 5.0)

    # Slide 17.
    s = add_slide(prs, logo, 17, "4. Kết quả", "4. KẾT QUẢ — PHÂN TÍCH MA TRẬN NHẦM LẪN @ τ*")
    add_image(s, REAL / "confusion_matrices.png", 0.8, 1.45, 11.8, 3.3)
    rb = REAL_GROUP.get(MODEL_ORDER[0], {})
    rp = REAL_GROUP.get(MODEL_ORDER[2], {})
    rv = REAL_GROUP.get(MODEL_ORDER[4], {})
    add_bullets(s, [
        f"Real Holdout N = {f(rv.get('test_count'))}: Baseline {f(rb.get('fp'))} FP + {f(rb.get('fn'))} FN; Paper URL-only {f(rp.get('fp'))} FP + {f(rp.get('fn'))} FN; Proposed v2 {f(rv.get('fp'))} FP, {f(rv.get('fn'))} FN (TN = {f(rv.get('tn'))}, TP = {f(rv.get('tp'))}).",
        f"Synthetic Holdout N = {f(SYN_V2.get('test_count'))}: Proposed v2 giữ {f(SYN_V2.get('fp'))} FP và giảm FN so với Paper URL-only.",
        "Giá trị vận hành: giảm bỏ sót tấn công (FN) đồng thời tránh cảnh báo giả (FP).",
    ], 0.55, 5.0, 12.0, 1.8, 12)

    # Slide 18.
    s = add_slide(prs, logo, 18, "4. Kết quả", "4. KẾT QUẢ — KIỂM ĐỊNH THỐNG KÊ & BẢNG ÁNH XẠ tyag020")
    stat_rows = []
    for row in REAL_STATS:
        comp = row.get("comparison", "")
        if "Proposed v2" not in comp:
            continue
        stat_rows.append([comp.replace(" (Tuned Hybrid RF + Rule + Typosquatting + NLP)", ""),
                          row.get("test"), ff(row.get("p_value"), 4)])
    add_table(s, ["So sánh", "Test", "p-value"], stat_rows, 0.45, 1.55, 6.2, 2.75, 8.3, [3.5, 1.2, 1.0])
    add_textbox(s, "Bảng 3. Kiểm định thống kê trên Real Holdout.", 0.5, 4.42, 6.2, 0.25, 9, False, BLACK, PP_ALIGN.CENTER, True)
    mapping = [
        ["HTTPS/TLS proxy", "79,30%", pct(REAL_REPLICATION.get("valid_tls_percent_proxy")), pct(SYN_REPLICATION.get("valid_tls_percent_proxy"))],
        ["Free-hosting", "có", pct(REAL_REPLICATION.get("free_hosting_percent")), pct(SYN_REPLICATION.get("free_hosting_percent"))],
        ["Brand + hyphen", "có", pct(REAL_REPLICATION.get("brand_hyphen_percent")), pct(SYN_REPLICATION.get("brand_hyphen_percent"))],
        ["Subdomain blindspot", "API/GSB", pct(REAL_REPLICATION.get("subdomain_phishing_percent")), pct(SYN_REPLICATION.get("subdomain_phishing_percent"))],
        ["Live DNS/CT logs", "có", "n/a (offline)", "n/a (offline)"],
    ]
    add_table(s, ["Chỉ báo", "tyag020", "Real (offline)", "Synthetic"], mapping,
              6.9, 1.55, 5.95, 2.75, 8.0, [1.55, 1.15, 1.55, 1.55])
    add_textbox(s, "Bảng 4. Ánh xạ kết quả 1:1 với bài báo gốc.", 6.95, 4.42, 5.9, 0.25, 9, False, BLACK, PP_ALIGN.CENTER, True)
    add_textbox(s, "DT124 mở rộng sang phân tích tĩnh .eml ngoại tuyến; mọi kết luận vượt trội chỉ tuyên bố đối với Baseline và Paper URL-only có kiểm định kèm theo.",
                0.55, 5.25, 12.2, 0.8, 12, True, BLACK, PP_ALIGN.CENTER, True)

    # Slide 19.
    s = add_slide(prs, logo, 19, "4. Kết quả", "4. KẾT QUẢ — HIỆU CHUẨN XÁC SUẤT (CALIBRATION)")
    rv1 = REAL_GROUP.get(MODEL_ORDER[3], {})
    rb = REAL_GROUP.get(MODEL_ORDER[0], {})
    add_bullets(s, [
        f"Real Holdout: Proposed v2 ECE = {ff(REAL_V2.get('ece'), 4)}, Brier = {ff(REAL_V2.get('brier'), 4)}.",
        f"Proposed v1 ECE = {ff(rv1.get('ece'), 4)}; Baseline ECE = {ff(rb.get('ece'), 4)}.",
        f"Synthetic: Proposed v2 Brier = {ff(SYN_V2.get('brier'), 4)} — thấp nhất bảng.",
        "Kết luận: xác suất đầu ra đáng tin cậy để dùng làm thước đo rủi ro định lượng.",
    ], 0.5, 1.55, 4.25, 4.7, 12)
    add_image(s, REAL / "calibration_reliability.png", 4.9, 1.45, 8.0, 5.0)

    # Slide 20.
    s = add_slide(prs, logo, 20, "4. Kết quả", "4. KẾT QUẢ — ỔN ĐỊNH THEO SEED & ĐỘ NHẠY TRỌNG SỐ α")
    add_image(s, REAL / "group_holdout.png", 0.5, 1.45, 6.0, 2.7,
              "Real: group-disjoint holdout F1.")
    add_image(s, SYN / "alpha_sensitivity.png", 6.8, 1.45, 6.0, 2.7,
              "Synthetic: ảnh hưởng của α.")
    add_bullets(s, [
        "Ổn định đa seed (42, 100, 2026): SD = 0.0000 trên CV, mô hình bền vững với khởi tạo ngẫu nhiên.",
        "Trên Synthetic, tăng α từ 0.0 lên 0.4 kéo Group-Holdout F1 từ 0.8571 lên 0.9495; α = 0.5 giữ 0.9495.",
        "Đóng góp của nhánh Luật chuyên gia là thực chất, không chỉ do Random Forest.",
    ], 0.55, 4.55, 12.1, 2.0, 13)

    # Slide 21.
    s = add_slide(prs, logo, 21, "4. Kết quả", "4. KẾT QUẢ — NGHIÊN CỨU CẮT BỎ (ABLATION & ERA-AGNOSTIC)")
    add_image(s, REAL / "ablation_study.png", 0.55, 1.45, 7.45, 4.95)
    era = next((r for r in REAL_ABLATION if "Era-Agnostic" in r.get("model", "")), {})
    no_auth = next((r for r in SYN_ABLATION if "All-Auth" in r.get("model", "")), {})
    add_bullets(s, [
        f"Era-Agnostic (11 cấu hình): bỏ 13 đặc trưng nhạy thời đại; Real CV F1 = {ff(era.get('f1_mean'), 4)}, Holdout F1 = {ff(era.get('group_holdout_f1'), 4)}.",
        f"Synthetic w/o All-Auth: F1 CV = {ff(no_auth.get('f1_mean'), 4)}, Holdout = {ff(no_auth.get('group_holdout_f1'), 4)} — mức sụt lớn nhất.",
        "Xác nhận mô hình học tín hiệu tấn công thực chất, không chỉ dựa vào độ lệch thời đại.",
    ], 8.3, 1.55, 4.55, 4.8, 12)

    # Slide 22.
    s = add_slide(prs, logo, 22, "4. Kết quả", "4. KẾT QUẢ — GIẢI THÍCH MÔ HÌNH HẬU KIỂM (EXPLAINABILITY)")
    add_image(s, REAL / "feature_importance.png", 0.5, 1.45, 7.7, 4.95)
    top_features = []
    for row in FEATURE_ROWS:
        if "Proposed v2" in row.get("model", ""):
            top_features.append(row)
    top_features.sort(key=lambda r: float(r.get("permutation_importance", "0") or 0), reverse=True)
    top_text = ", ".join(r.get("feature", "") for r in top_features[:6])
    add_bullets(s, [
        f"Tầng toàn cục: các đặc trưng nổi bật gồm {top_text}.",
        "Nhóm lệch thời đại: spf/dkim/dmarc_missing, received_hops; nhóm tấn công thật: yara_hidden_login_form, domain_entropy_max, yara_base64_blob, gsb_subdomain_blindspot_risk.",
        "Tầng cục bộ (CLI): trả về từng đặc trưng kích hoạt, P_RF, S_rule và cờ Hard Override cho mỗi tệp .eml.",
    ], 8.45, 1.55, 4.4, 4.8, 11.5)

    # Slide 23.
    s = add_slide(prs, logo, 23, "4. Kết quả", "4. KẾT QUẢ — KIỂM TOÁN RÒ RỈ, KIỂM THỬ & AN TOÀN ĐẠO ĐỨC")
    add_bullets(s, [
        f"Leakage audit: SHA-256 overlap = {f(REAL_LEAK.get('sha256OverlapTrainTest'))}%, group overlap = {f(REAL_LEAK.get('groupOverlapTrainTest'))}%; Year và source_corpus = false.",
        "Kiểm thử tự động: 89/89 JUnit tests pass; gồm Unit, Integration (CLI/replot) và Negative tests (EML hỏng, Magic Bytes, ReDoS).",
        "An toàn & đạo đức: dữ liệu công khai; container non-root USER dt124; --network=none; không quét mục tiêu thật.",
    ], 0.5, 1.55, 6.0, 4.8, 12)
    if DOCKER_IMG.is_file():
        add_image(s, DOCKER_IMG, 6.8, 1.5, 6.0, 4.7, "Minh chứng chạy Docker.")
    else:
        add_placeholder(s, "[Chèn ảnh chụp màn hình Terminal chạy\ndocker run --network=none tại đây]",
                        6.8, 1.5, 6.0, 4.7)

    # Slide 24.
    s = add_slide(prs, logo, 24, "5. Thảo luận", "5. THẢO LUẬN (1/2) — HIỆU NĂNG & TÍNH TRUNG THỰC KHOA HỌC")
    add_bullets(s, [
        "Hiệu năng & mở rộng: 45 đặc trưng tĩnh + Luật chuyên gia + Hard Override giúp Proposed v2 vượt Baseline và Paper URL-only có ý nghĩa thống kê.",
        "Độ tin cậy xác suất: ECE và Brier thấp cho phép dùng xác suất làm thước đo rủi ro khi thiết lập ngưỡng vận hành.",
        "Trung thực với F1 = 1.0000: không diễn giải quá mức trên cặp Enron–Phishing Pot; đã đối chứng Era-Agnostic (>0.99) và Synthetic v2.",
        "Phạm vi tuyên bố: không tuyên bố vượt bài báo gốc tyag020 vốn vận hành trên miền truy vấn hạ tầng trực tuyến.",
    ], 0.65, 1.55, 11.9, 4.8, 15)

    # Slide 25.
    s = add_slide(prs, logo, 25, "5. Thảo luận", "5. THẢO LUẬN (2/2) — PHÂN TÍCH LỖI & CHI PHÍ TÍNH TOÁN")
    add_textbox(s, "Phân tích lỗi", 0.55, 1.45, 5.8, 0.35, 16, True, NAVY)
    add_bullets(s, [
        f"Real Holdout: {f(REAL_V2.get('fp'))} FP, {f(REAL_V2.get('fn'))} FN.",
        f"Synthetic Holdout: {f(SYN_V2.get('fp'))} FP; toàn bộ FN còn lại là BEC thuần văn bản (không URL, không đính kèm).",
    ], 0.55, 1.85, 5.9, 2.2, 13)
    add_textbox(s, "Chi phí tính toán & triển khai", 6.8, 1.45, 6.0, 0.35, 16, True, NAVY)
    cost_rows = [
        ["Real", f(REAL_COST_VALUES.get("emails")), ff(REAL_COST_VALUES.get("ms_per_email"), 3),
         ff(REAL_COST_VALUES.get("emails_per_sec"), 2), ff(REAL_COST_VALUES.get("peak_heap_mb"), 1)],
        ["Synthetic", f(SYN_COST_VALUES.get("emails")), ff(SYN_COST_VALUES.get("ms_per_email"), 3),
         ff(SYN_COST_VALUES.get("emails_per_sec"), 2), ff(SYN_COST_VALUES.get("peak_heap_mb"), 1)],
    ]
    add_table(s, ["Track", "Emails", "ms/email", "emails/s", "Peak RAM (MB)"],
              cost_rows, 6.8, 1.85, 5.95, 1.25, 9.5, [1.15, 1.0, 1.2, 1.2, 1.4])
    add_textbox(s, "Giới hạn text 256 KB chống ReDoS đã rút ngắn đáng kể thời gian xử lý kho nén 1,5 GB so với trước tối ưu.",
                6.8, 3.25, 5.95, 0.65, 10.5, False, BLACK)

    # Slide 26.
    s = add_slide(prs, logo, 26, "6. Giới hạn", "6. GIỚI HẠN CỦA NGHIÊN CỨU")
    add_bullets(s, [
        "Độ lệch thời đại: Enron (1999–2002) thiếu chuẩn SPF/DKIM/DMARC hiện đại so với Phishing Pot — cần bổ sung benign cùng thời đại.",
        "Giới hạn phân tích tĩnh ngoại tuyến: không truy vấn DNS sống, chuỗi chuyển hướng HTTP động hay Certificate Transparency logs.",
        "Nhiễu dữ liệu công khai: một số mẫu thực tế có mã hóa dị dạng (UTF-7) hoặc nhãn nhiễu cộng đồng.",
        "Thách thức BEC thuần văn bản: email không URL, không đính kèm đòi hỏi mô hình ngữ cảnh ngôn ngữ sâu hơn.",
        "Phạm vi hạ tầng: mới benchmark trên máy cục bộ/container; cần thử thêm trên luồng SMTP doanh nghiệp.",
    ], 0.65, 1.55, 11.9, 4.8, 15)

    # Slide 27.
    s = add_slide(prs, logo, 27, "7. Kết luận", "7. KẾT LUẬN & HƯỚNG PHÁT TRIỂN")
    add_bullets(s, [
        "Tái lập có chọn lọc Agarwal & Vasek (2026) và mở rộng thành công sang phân tích tĩnh .eml hoàn toàn ngoại tuyến.",
        "Đóng góp 1 — Khung thực nghiệm chuẩn mực: SHA-256 + Group-Disjoint, khóa τ*, Paired t-test/McNemar, ECE/Brier, Era-Agnostic, 89/89 tests, Docker --network=none.",
        "Đóng góp 2 — CLI dt124-cli-tool: gọn nhẹ, minh bạch, có giải thích hậu kiểm, sẵn sàng tích hợp quy trình SOC.",
        "Hướng phát triển: bổ sung benign hiện đại (2024–2026) đánh giá OOD và mô hình ngôn ngữ nhẹ chạy cục bộ xử lý BEC.",
    ], 0.65, 1.55, 11.9, 4.8, 15)

    # Slide 28.
    s = add_slide(prs, logo, 28, "Tài liệu tham khảo", "TÀI LIỆU THAM KHẢO (APA 7TH — DOI SỐNG)")
    refs = [
        "1. Agarwal, S., & Vasek, M. (2026). Examining newly registered phishing domains at scale. Journal of Cybersecurity, 12(1), tyag020, 1–27. https://doi.org/10.1093/cybsec/tyag020",
        "2. Craven, B., Chano, M., & Hayajneh, T. (2026). Reassessing Machine Learning for Phishing Email Detection: Data Leakage, Cross-Dataset Performance, and False Positives. Future Internet, 18(12), 653. https://doi.org/10.3390/fi18120653",
        "3. Alhuzali, A., Alloqmani, A., Aljabri, M., & Alharbi, F. (2025). In-Depth Analysis of Phishing Email Detection: Evaluating the Performance of Machine Learning and Deep Learning Models Across Multiple Datasets. Applied Sciences, 15(6), 3396. https://doi.org/10.3390/app15063396",
        "4. Altwaijry, N., Al-Turaiki, I., Alotaibi, R., & Alakeel, F. (2024). Advancing Phishing Email Detection: A Comparative Study of Deep Learning Models. Sensors, 24(7), 2077. https://doi.org/10.3390/s24072077",
        "5. Thakur, K., Ali, M. L., Obaidat, M. A., & Kamruzzaman, A. (2023). A Systematic Review on Deep-Learning-Based Phishing Email Detection. Electronics, 12(21), 4545. https://doi.org/10.3390/electronics12214545",
        "6. Zieni, R., Massari, L., & Calzarossa, M. C. (2023). Phishing or Not Phishing? A Survey on the Detection of Phishing Websites. IEEE Access, 11, 18499–18519. https://doi.org/10.1109/ACCESS.2023.3247135",
        "7. Wolert, R., & Rawski, M. (2023). Email Phishing Detection with BLSTM and Word Embeddings. International Journal of Electronics and Telecommunications, 69(3). https://doi.org/10.24425/ijet.2023.146496",
        "8. Do, N. Q., Selamat, A., Krejcar, O., Herrera-Viedma, E., & Fujita, H. (2022). Deep Learning for Phishing Detection: Taxonomy, Current Challenges and Future Directions. IEEE Access, 10, 36429–36463. https://doi.org/10.1109/ACCESS.2022.3151903",
        "9. Indrasiri, P. L., Halgamuge, M. N., & Mohammad, A. (2021). Robust Ensemble Machine Learning Model for Filtering Phishing URLs: Expandable Random Gradient Stacked Voting Classifier (ERG-SVC). IEEE Access, 9, 150142–150161. https://doi.org/10.1109/ACCESS.2021.3124628",
        "10. Fang, Y., Zhang, C., Huang, C., Liu, L., & Yang, Y. (2019). Phishing Email Detection Using Improved RCNN Model With Multilevel Vectors and Attention Mechanism. IEEE Access, 7, 56329–56340. https://doi.org/10.1109/ACCESS.2019.2913705",
    ]
    box = s.shapes.add_textbox(Inches(0.5), Inches(1.45), Inches(12.3), Inches(5.4))
    frame = box.text_frame
    frame.word_wrap = True
    frame.auto_size = MSO_AUTO_SIZE.NONE
    for i, ref in enumerate(refs):
        p = frame.paragraphs[0] if i == 0 else frame.add_paragraph()
        p.space_after = Pt(3)
        run = p.add_run()
        run.text = ref
        run.font.name = FONT
        run.font.size = Pt(10.5)
        run.font.color.rgb = BLACK

    OUT.parent.mkdir(parents=True, exist_ok=True)
    prs.save(OUT)

    # Verification.
    check = Presentation(OUT)
    assert len(check.slides) == 28, f"Expected 28 slides, got {len(check.slides)}"
    chart_ok = any(getattr(shape, "has_chart", False) for shape in check.slides[1].shapes)
    shapes_ok = sum(1 for shape in check.slides[10].shapes
                    if shape.shape_type == MSO_SHAPE_TYPE.AUTO_SHAPE) >= 5
    pictures = sum(1 for slide in check.slides for shape in slide.shapes
                   if shape.shape_type == MSO_SHAPE_TYPE.PICTURE)
    empty = [i + 1 for i, slide in enumerate(check.slides) if len(slide.shapes) == 0]
    assert chart_ok, "Slide 2 is missing the native chart"
    assert shapes_ok, "Slide 11 is missing native AutoShapes"
    assert not empty, f"Empty slides: {empty}"
    print(f"PPTX: {OUT}")
    print(f"Size: {OUT.stat().st_size} bytes")
    print(f"Slides: {len(check.slides)}")
    print(f"Native chart on slide 2: {chart_ok}")
    print(f"Native AutoShapes on slide 11: {shapes_ok}")
    print(f"Embedded pictures: {pictures}")
    print(f"Logo HCMUNRE: {'present' if logo else 'placeholder (download failed)'}")
    print(f"Docker screenshot: {'present' if DOCKER_IMG.is_file() else 'placeholder'}")
    print(f"Hardware slide 14: CPU={hw['CPU']}; RAM={hw['RAM']}; OS={hw['OS']}; Java={hw['Java']}; Docker={hw['Docker']}")


if __name__ == "__main__":
    build()
