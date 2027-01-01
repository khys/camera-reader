#!/usr/bin/env python3
"""Worst-case layout previews (preview/*.png) rendered with PIL.

These mirror the Compose layouts in MainActivity / ResultActivity /
ScanActivity (frozen multi-code selection) /
WidgetConfigureActivity and the Glance widget tiles at 320dp width
with 1.3x font scale, a long URL, and the status-bar inset, so
overflow and overlap can be checked before the app reaches a device.
Sizes follow ui-kit FlatTheme (buttons 48dp/15sp, tile buttons
56dp/16sp). Home/result/widget-config are rendered in both light
and dark palettes (v1.5); the scan screen is always dark.
tests/check-screen-previews.sh requires one preview per screen.
Run: python3 tools/make-previews.py
"""
import os
import textwrap

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
OUT = os.path.join(ROOT, "preview")
FONT = "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"
FONT_BOLD = "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"

BG = (0xF7, 0xF8, 0xFA)
CARD = (0xFF, 0xFF, 0xFF)
BORDER = (0xDC, 0xE0, 0xE4)
NAVY = (0x23, 0x2F, 0x3E)
SECONDARY = (0xF2, 0xF4, 0xF6)
INK = (0x23, 0x2F, 0x3E)
MUTED = (0x6B, 0x76, 0x84)
ACCENT = (0x14, 0x7D, 0x82)
ACCENT_LIGHT = (0xE7, 0xF2, 0xF2)
CHARCOAL = (0x1D, 0x21, 0x29)
CHARCOAL_CELL = (0x2A, 0x2F, 0x38)
WHITE = (0xF5, 0xF7, 0xFA)

# Dark palette (ui-kit FlatPalettes.Dark); swapped in by main()
# for the *-dark-320-font13.png renders. NAVY stays the accent;
# in dark the primary button accent lightens toward white.
DARK = {
    "BG": (0x12, 0x14, 0x17), "CARD": (0x1C, 0x1F, 0x24),
    "BORDER": (0x3A, 0x41, 0x4A), "NAVY": (0x8A, 0x97, 0xA8),
    "SECONDARY": (0x26, 0x2B, 0x32), "INK": (0xF2, 0xF4, 0xF6),
    "MUTED": (0xAD, 0xB5, 0xBD), "ACCENT_LIGHT": (0x26, 0x2B, 0x32),
}
SUFFIX = ""    # "-dark" while rendering the dark palette

S = 2          # px per dp
FS = 1.3       # font scale (worst case)
W = 320 * S    # narrow width


def font(sp, bold=False):
    return ImageFont.truetype(FONT_BOLD if bold else FONT,
                              round(sp * S * FS))


def wrap(draw, text, fnt, max_width):
    lines = []
    for paragraph in text.split("\n"):
        line = ""
        for ch in paragraph:
            if draw.textlength(line + ch, font=fnt) > max_width and line:
                lines.append(line)
                line = ch
            else:
                line += ch
        lines.append(line)
    return lines


def text_block(draw, x, y, text, sp, color, bold=False, max_width=None):
    fnt = font(sp, bold)
    line_h = round(sp * S * FS * 1.35)
    for line in wrap(draw, text, fnt, max_width or (W - 2 * x)):
        draw.text((x, y), line, font=fnt, fill=color)
        y += line_h
    return y


def card(draw, x, y, w, h):
    draw.rounded_rectangle([x, y, x + w, y + h], radius=12 * S,
                           fill=CARD, outline=BORDER, width=S)


def status_bar(draw, height_dp=24):
    draw.rectangle([0, 0, W, height_dp * S], fill=BG)
    fnt = font(11)
    draw.text((16 * S, 4 * S), "15:45", font=fnt, fill=INK)
    return height_dp * S


def scan_button(draw, x, y, w, label):
    h = 76 * S
    draw.rounded_rectangle([x, y, x + w, y + h], radius=12 * S,
                           fill=ACCENT_LIGHT, outline=BORDER, width=S)
    f1 = font(18, bold=True)
    f2 = font(18, bold=True)
    tw = draw.textlength(label, font=f1)
    draw.text((x + (w - tw) / 2, y + 10 * S), label, font=f1, fill=INK)
    tw = draw.textlength("読み取る", font=f2)
    draw.text((x + (w - tw) / 2, y + 38 * S), "読み取る",
              font=f2, fill=INK)
    return y + h


def compact_button(draw, x, y, w, label):
    h = 56 * S
    draw.rounded_rectangle([x, y, x + w, y + h], radius=12 * S,
                           fill=SECONDARY, outline=BORDER, width=S)
    fnt = font(16, bold=True)
    tw = draw.textlength(label, font=fnt)
    assert tw <= w - 16 * S, (label, tw, w)
    draw.text((x + (w - tw) / 2, y + 14 * S), label, font=fnt,
              fill=INK)
    return y + h


def plain_button(draw, x, y, w, label, bold=False):
    h = 48 * S
    draw.rounded_rectangle([x, y, x + w, y + h], radius=9 * S,
                           fill=SECONDARY, outline=BORDER, width=S)
    fnt = font(15, bold=bold)
    tw = draw.textlength(label, font=fnt)
    assert tw <= w - 16 * S, (label, tw, w)
    draw.text((x + (w - tw) / 2, y + 10 * S), label, font=fnt,
              fill=INK)
    return y + h


def home_preview():
    img = Image.new("RGB", (W, 3400), BG)
    draw = ImageDraw.Draw(img)
    x, w = 16 * S, W - 32 * S
    inner = w - 32 * S
    probe = ImageDraw.Draw(Image.new("RGB", (10, 10)))

    def wrapped_h(text, sp, max_width):
        return len(wrap(probe, text, font(sp), max_width)) \
            * round(sp * S * FS * 1.35)

    y = status_bar(draw) + 16 * S
    y = text_block(draw, x, y, "スキャン", 26, INK, bold=True)
    y = text_block(draw, x, y + 4 * S,
                   "QRコードとバーコードを読み取ります。"
                   "内容は確認してから開きます。", 13, MUTED)

    # Scan card: compact 2x2 grid (QR / barcode / photo / video),
    # description, camera target status (long fallback label is
    # the worst case) and the chooser button.
    desc = ("結果に写真が出ます。複数あるときは選べます。"
            "初回だけカメラの許可が要ります。")
    target = ("起動先: 選択したカメラアプリが見つからないため、"
              "標準カメラを開きます")
    h = (16 * S + 56 * S + 8 * S + 56 * S + 12 * S
         + wrapped_h(desc, 13, inner) + 12 * S
         + wrapped_h(target, 13, inner) + 8 * S + 52 * S + 16 * S)
    card(draw, x, y + 16 * S, w, h)
    bw = (inner - 8 * S) // 2
    by = y + 32 * S
    compact_button(draw, x + 16 * S, by, bw, "QRコード")
    compact_button(draw, x + 16 * S + bw + 8 * S, by, bw,
                   "バーコード")
    by += 56 * S + 8 * S
    compact_button(draw, x + 16 * S, by, bw, "写真")
    compact_button(draw, x + 16 * S + bw + 8 * S, by, bw, "ビデオ")
    cy = by + 56 * S + 12 * S
    cy = text_block(draw, x + 16 * S, cy, desc, 13, MUTED,
                    max_width=inner)
    cy = text_block(draw, x + 16 * S, cy + 12 * S, target, 13,
                    INK, max_width=inner)
    plain_button(draw, x + 16 * S, cy + 8 * S, inner,
                 "起動するカメラを選ぶ")
    y = y + 16 * S + h

    # History card with long entries (worst case) + delete buttons.
    entries = [
        ("very-long-subdomain.example-store.co.jp",
         "QRコード ・ 12/27 18:45"),
        ("4901234567894", "JAN/EAN-13 ・ 12/27 18:40"),
        ("Wi-Fi: HomeNetwork-5GHz-very-long-ssid-name",
         "QRコード ・ 12/26 09:12"),
    ]
    # Row height mirrors the app: label ellipsized to 2 lines,
    # meta may wrap; the row grows to fit.
    def entry_lines(label, meta):
        text_w = inner - 24 * S - 76 * S
        label_lines = min(2, len(wrap(probe, label, font(15),
                                      text_w)))
        meta_lines = len(wrap(probe, meta, font(12), text_w))
        return label_lines, meta_lines

    def row_height(label, meta):
        label_lines, meta_lines = entry_lines(label, meta)
        return (12 * S + label_lines * round(15 * S * FS * 1.35)
                + 2 * S + meta_lines * round(12 * S * FS * 1.35)
                + 12 * S)

    h = (16 * S + round(16 * S * FS * 1.35)
         + sum(10 * S + row_height(label, meta)
               for label, meta in entries)
         + 14 * S + 52 * S + 16 * S)
    card(draw, x, y + 12 * S, w, h)
    cy = y + 12 * S + 16 * S
    cy = text_block(draw, x + 16 * S, cy, "履歴", 16, INK,
                    bold=True, max_width=inner)
    for label, meta in entries:
        ry = cy + 10 * S
        row_h = row_height(label, meta)
        draw.rounded_rectangle(
            [x + 16 * S, ry, x + 16 * S + inner, ry + row_h],
            radius=10 * S, fill=BG, outline=BORDER, width=S)
        text_w = inner - 24 * S - 76 * S
        label_lines, _ = entry_lines(label, meta)
        lines = wrap(probe, label, font(15), text_w)
        if len(lines) > 2:
            lines = lines[:2]
            lines[1] = lines[1][:-1] + "…"
        ly = ry + 12 * S
        for line in lines:
            draw.text((x + 28 * S, ly), line, font=font(15, bold=True),
                      fill=INK)
            ly += round(15 * S * FS * 1.35)
        text_block(draw, x + 28 * S, ly + 2 * S, meta, 12, MUTED,
                   max_width=text_w)
        # Delete button.
        dx = x + 16 * S + inner - 12 * S - 64 * S
        dy = ry + (row_h - 44 * S) // 2
        draw.rounded_rectangle([dx, dy, dx + 64 * S, dy + 44 * S],
                               radius=10 * S, fill=CARD,
                               outline=BORDER, width=S)
        fnt = font(14)
        tw = draw.textlength("削除", font=fnt)
        draw.text((dx + (64 * S - tw) / 2, dy + 9 * S), "削除",
                  font=fnt, fill=INK)
        cy = ry + row_h
    plain_button(draw, x + 16 * S, cy + 14 * S, inner,
                 "履歴をすべて削除")
    y = y + 12 * S + h

    # Display card: theme selector (system full width, then
    # light/dark halves; ui-kit FlatThemeModeSelector, 48dp rows).
    h = (16 * S + round(16 * S * FS * 1.35) + 8 * S
         + round(14 * S * FS * 1.35) + 8 * S + 48 * S + 6 * S
         + 48 * S + 16 * S)
    card(draw, x, y + 12 * S, w, h)
    cy = y + 12 * S + 16 * S
    cy = text_block(draw, x + 16 * S, cy, "表示", 16, INK,
                    bold=True, max_width=inner)
    cy = text_block(draw, x + 16 * S, cy + 8 * S, "表示テーマ",
                    14, INK, max_width=inner)
    oy = cy + 8 * S
    for label, ox, ow, selected in [
            ("システムに従う", x + 16 * S, inner, True),
            ("明るい", x + 16 * S, (inner - 6 * S) // 2, False),
            ("暗い", x + 16 * S + (inner - 6 * S) // 2 + 6 * S,
             (inner - 6 * S) // 2, False)]:
        if label == "明るい":
            oy += 48 * S + 6 * S
        draw.rounded_rectangle(
            [ox, oy, ox + ow, oy + 48 * S], radius=11 * S,
            fill=SECONDARY if selected else CARD,
            outline=NAVY if selected else BORDER,
            width=2 * S if selected else S)
        fnt = font(14, bold=selected)
        tw = draw.textlength(label, font=fnt)
        assert tw <= ow - 8 * S, (label, tw, ow)
        draw.text((ox + (ow - tw) / 2, oy + 12 * S), label,
                  font=fnt, fill=INK)
    y = y + 12 * S + h

    # Diagnostics card.
    note = ("不具合の連絡用に、アプリの状態とログを送信します。"
            "読み取った内容・履歴・写真は含みません。")
    status = ("最終送信：まだありません\n"
              "未送信のクラッシュ記録：ありません")
    h = (16 * S + round(16 * S * FS * 1.35) + 4 * S
         + wrapped_h(note, 13, inner) + 8 * S
         + wrapped_h(status, 13, inner) + 10 * S + 52 * S + 16 * S)
    card(draw, x, y + 12 * S, w, h)
    cy = y + 12 * S + 16 * S
    cy = text_block(draw, x + 16 * S, cy, "診断", 16, INK,
                    bold=True, max_width=inner)
    cy = text_block(draw, x + 16 * S, cy + 4 * S, note, 13, MUTED,
                    max_width=inner)
    cy = text_block(draw, x + 16 * S, cy + 8 * S, status, 13, INK,
                    max_width=inner)
    plain_button(draw, x + 16 * S, cy + 10 * S, inner,
                 "レポートを送信")
    y = y + 12 * S + h
    img.crop((0, 0, W, y + 16 * S)).save(
        os.path.join(OUT, "home" + SUFFIX + "-320-font13.png"))
    print("wrote preview/home" + SUFFIX + "-320-font13.png")


def result_preview():
    img = Image.new("RGB", (W, 1700), BG)
    draw = ImageDraw.Draw(img)
    y = status_bar(draw) + 16 * S
    y = text_block(draw, 16 * S, y, "読み取り結果", 22, INK, bold=True)
    y = text_block(draw, 16 * S, y + 4 * S,
                   "QRコード",
                   13, MUTED)
    # Photo card with a boxed fake QR.
    x, w = 16 * S, W - 32 * S
    photo_h = 190 * S
    card(draw, x, y + 14 * S, w, photo_h + 52 * S)
    px, py, pw = x + 16 * S, y + 14 * S + 16 * S, w - 32 * S
    draw.rectangle([px, py, px + pw, py + photo_h - 32 * S],
                   fill=(0xDD, 0xE3, 0xE8))
    qx, qy, qs = px + 60 * S, py + 30 * S, 90 * S
    draw.rectangle([qx, qy, qx + qs, qy + qs], fill=(255, 255, 255))
    for (fx, fy) in [(0, 0), (1, 0), (0, 1)]:
        bx = qx + fx * (qs - 28 * S) + 6 * S
        by = qy + fy * (qs - 28 * S) + 6 * S
        draw.rectangle([bx, by, bx + 22 * S, by + 22 * S],
                       outline=INK, width=4 * S)
        draw.rectangle([bx + 7 * S, by + 7 * S, bx + 15 * S,
                        by + 15 * S], fill=INK)
    draw.rounded_rectangle(
        [qx - 4 * S, qy - 4 * S, qx + qs + 4 * S, qy + qs + 4 * S],
        radius=6 * S, outline=(0x4C, 0xC3, 0xC7), width=3 * S)
    # Second unboxed code beside it.
    draw.rectangle([px + pw - 70 * S, py + 40 * S,
                    px + pw - 16 * S, py + 94 * S],
                   fill=(255, 255, 255), outline=MUTED, width=S)
    text_block(draw, px, py + photo_h - 32 * S + 8 * S,
               "四角で囲んだコードを読み取りました。写真は保存されません。",
               12, MUTED, max_width=pw)
    y = y + 14 * S + photo_h + 52 * S
    # Content card with a long URL.
    url = ("https://example.com/very/long/path/to/some/page"
           "?campaign=spring-sale-2026&store=tokyo-0123")
    probe = ImageDraw.Draw(Image.new("RGB", (10, 10)))
    url_lines = wrap(probe, url, font(15), w - 32 * S)
    h = 16 * S + round(24 * S * FS * 1.35) + 6 * S \
        + len(url_lines) * round(15 * S * FS * 1.35) + 16 * S
    card(draw, x, y + 14 * S, w, h)
    cy = y + 14 * S + 16 * S
    cy = text_block(draw, x + 16 * S, cy, "example.com", 24, INK,
                    bold=True, max_width=w - 32 * S)
    text_block(draw, x + 16 * S, cy + 6 * S, url, 15, MUTED,
               max_width=w - 32 * S)
    y = y + 14 * S + h
    # Buttons.
    def button(yy, label, fill, color, bx=None, bw=None):
        bx = x if bx is None else bx
        bw = w if bw is None else bw
        draw.rounded_rectangle([bx, yy, bx + bw, yy + 52 * S],
                               radius=10 * S, fill=fill,
                               outline=BORDER if fill == CARD else None,
                               width=S)
        fnt = font(16, bold=(fill == NAVY))
        tw = draw.textlength(label, font=fnt)
        draw.text((bx + (bw - tw) / 2, yy + 12 * S), label,
                  font=fnt, fill=color)
        return yy + 52 * S
    y = button(y + 14 * S, "開く", NAVY, (255, 255, 255))
    half = (w - 12 * S) // 2
    button(y + 10 * S, "コピー", CARD, INK, x, half)
    y = button(y + 10 * S, "共有", CARD, INK, x + half + 12 * S, half)
    y = button(y + 10 * S, "続けて読む", CARD, INK)
    img.crop((0, 0, W, y + 16 * S)).save(
        os.path.join(OUT, "result" + SUFFIX + "-320-font13.png"))
    print("wrote preview/result" + SUFFIX + "-320-font13.png")


def result_jan_preview():
    # JAN result with the price button shown (price checker
    # installed): price primary, web search plain below it.
    img = Image.new("RGB", (W, 1400), BG)
    draw = ImageDraw.Draw(img)
    y = status_bar(draw) + 16 * S
    y = text_block(draw, 16 * S, y, "読み取り結果", 22, INK, bold=True)
    y = text_block(draw, 16 * S, y + 4 * S, "JAN/EAN-13", 13, MUTED)
    x, w = 16 * S, W - 32 * S
    h = 16 * S + round(28 * S * FS * 1.35) + 16 * S
    card(draw, x, y + 14 * S, w, h)
    # Barcode value auto-sizes down to one line (28sp max).
    jan = "4901234567894"
    sp = 28
    while sp > 14 and draw.textlength(jan, font=font(sp, bold=True)) \
            > w - 32 * S:
        sp -= 1
    fnt = font(sp, bold=True)
    draw.text((x + 16 * S, y + 14 * S + 16 * S), jan, font=fnt,
              fill=INK)
    y = y + 14 * S + h

    def button(yy, label, fill, color, bx=None, bw=None):
        bx = x if bx is None else bx
        bw = w if bw is None else bw
        draw.rounded_rectangle([bx, yy, bx + bw, yy + 52 * S],
                               radius=10 * S, fill=fill,
                               outline=BORDER if fill == CARD else None,
                               width=S)
        fnt = font(16, bold=(fill == NAVY))
        tw = draw.textlength(label, font=fnt)
        draw.text((bx + (bw - tw) / 2, yy + 12 * S), label,
                  font=fnt, fill=color)
        return yy + 52 * S
    y = button(y + 14 * S, "価格を調べる", NAVY, (255, 255, 255))
    y = button(y + 10 * S, "この番号で検索", CARD, INK)
    half = (w - 12 * S) // 2
    button(y + 10 * S, "コピー", CARD, INK, x, half)
    y = button(y + 10 * S, "共有", CARD, INK, x + half + 12 * S, half)
    y = button(y + 10 * S, "続けて読む", CARD, INK)
    img.crop((0, 0, W, y + 16 * S)).save(
        os.path.join(OUT, "result-jan" + SUFFIX + "-320-font13.png"))
    print("wrote preview/result-jan" + SUFFIX + "-320-font13.png")


def widget_preview():
    # Strict cases based on the real placement that looked
    # cramped: about two columns wide (160-180dp) with four
    # tiles, at normal and 1.3x font. Labels are the short
    # QR / コード / 写真 / ビデオ; the text size mirrors
    # Scan.widgetLabelTextSizeSp (3dp padding, 2dp gaps, longest
    # label 3 full-width characters) and each label is asserted
    # to fit its tile with the measured glyph width, not just
    # the em estimate.
    glyphs = {}
    for name in ("qr", "barcode", "camera", "video"):
        glyphs[name] = Image.open(os.path.join(
            ROOT, "app/src/main/res/drawable-xxxhdpi/"
            "ic_widget_%s.png" % name))
    labels = [("qr", "QR"), ("barcode", "コード"),
              ("camera", "写真"), ("video", "ビデオ")]

    def label_sp(width_dp, tiles, font_scale):
        tile = (width_dp - 6 - 2 * (tiles - 1)) / tiles
        fit = (tile - 2) / (3 * font_scale)
        stepped = int(fit * 2) / 2
        return max(8.0, min(12.0, stepped)), tile

    def draw_widget(draw, img, x, y, width_dp, height_dp,
                    shown, font_scale):
        sp, tile = label_sp(width_dp, len(shown), font_scale)
        fnt = ImageFont.truetype(
            FONT_BOLD, round(sp * S * font_scale))
        draw.rectangle([x, y, x + width_dp * S,
                        y + height_dp * S], fill=CHARCOAL)
        sizes = []
        for i, (name, label) in enumerate(shown):
            cx = x + round((3 + i * (tile + 2)) * S)
            cw = round(tile * S)
            draw.rectangle([cx, y + 3 * S, cx + cw,
                            y + (height_dp - 3) * S],
                           fill=CHARCOAL_CELL)
            g = glyphs[name].resize((24 * S, 24 * S),
                                    Image.LANCZOS)
            gy = y + (height_dp * S - 24 * S
                      - round(sp * font_scale * 1.35 * S)) // 2
            img.paste(g, (cx + (cw - 24 * S) // 2, gy), g)
            tw = draw.textlength(label, font=fnt)
            assert tw <= cw - 2 * S, (label, sp, tw, cw)
            draw.text((cx + (cw - tw) / 2, gy + 26 * S), label,
                      font=fnt, fill=WHITE)
            sizes.append(sp)
        return sizes

    cases = [
        ("170dp 4タイル フォント1.0（実機配置相当）",
         170, 64, labels, 1.0),
        ("160dp 4タイル フォント1.3（最悪ケース）",
         160, 64, labels, 1.3),
        ("180dp 4タイル フォント1.3",
         180, 64, labels, 1.3),
        ("320dp 4タイル フォント1.3（広い配置）",
         320, 80, labels, 1.3),
        ("150dp 2タイル フォント1.3（QR＋写真のみ）",
         150, 64, [labels[0], labels[2]], 1.3),
    ]
    img = Image.new("RGB", (W, 1100), (0xE8, 0xEA, 0xEE))
    draw = ImageDraw.Draw(img)
    y = 12 * S
    for caption, width_dp, height_dp, shown, font_scale in cases:
        draw.text((16 * S, y), caption, font=font(11), fill=INK)
        y += 18 * S
        x = 16 * S if width_dp <= 288 else 0
        sizes = draw_widget(draw, img, x, y, width_dp,
                            height_dp, shown, font_scale)
        print("widget case %s: label sizes (sp) %s"
              % (caption, sizes))
        y += (height_dp + 14) * S
    img.crop((0, 0, W, y)).save(os.path.join(OUT, "widget.png"))
    print("wrote preview/widget.png")

def widget_config_preview():
    img = Image.new("RGB", (W, 1200), BG)
    draw = ImageDraw.Draw(img)
    y = status_bar(draw) + 16 * S
    y = text_block(draw, 16 * S, y, "ウィジェットの表示項目", 20,
                   INK, bold=True)
    y = text_block(draw, 16 * S, y + 6 * S,
                   "消したボタンの分だけ、残りが広がります。"
                   "この設定はこのウィジェットだけに効きます。",
                   13, MUTED)
    x, w = 16 * S, W - 32 * S
    rows = [("QRコードボタン", True), ("バーコードボタン", True),
            ("写真ボタン", False), ("ビデオボタン", True)]
    h = 16 * S + len(rows) * 52 * S + 16 * S
    card(draw, x, y + 14 * S, w, h)
    cy = y + 14 * S + 16 * S
    for label, on in rows:
        fnt = font(16)
        tw = draw.textlength(label, font=fnt)
        assert tw <= w - 32 * S - 64 * S, (label, tw)
        draw.text((x + 16 * S, cy + 12 * S), label, font=fnt, fill=INK)
        # Switch: 52x32dp pill, navy when on.
        sx = x + w - 16 * S - 52 * S
        draw.rounded_rectangle([sx, cy + 10 * S, sx + 52 * S,
                                cy + 42 * S], radius=16 * S,
                               fill=NAVY if on else BORDER)
        knob_x = sx + (24 * S if on else 4 * S)
        draw.ellipse([knob_x, cy + 14 * S, knob_x + 24 * S,
                      cy + 38 * S], fill=(255, 255, 255))
        cy += 52 * S
    y = y + 14 * S + h
    # FlatButton: navy, 48dp, 15sp.
    draw.rounded_rectangle([x, y + 14 * S, x + w, y + 62 * S],
                           radius=9 * S, fill=NAVY)
    fnt = font(15)
    tw = draw.textlength("完了", font=fnt)
    draw.text((x + (w - tw) / 2, y + 24 * S), "完了", font=fnt,
              fill=(255, 255, 255))
    img.crop((0, 0, W, y + 78 * S)).save(
        os.path.join(OUT, "widget-config" + SUFFIX + "-320-font13.png"))
    print("wrote preview/widget-config" + SUFFIX + "-320-font13.png")


def scan_preview():
    # Frozen multi-code selection (dark panel) at worst case:
    # long URL card + JAN card + Wi-Fi card.
    img = Image.new("RGB", (W, 1600), CHARCOAL)
    draw = ImageDraw.Draw(img)
    y = 24 * S  # status-bar inset
    photo_h = 200 * S
    draw.rectangle([0, y, W, y + photo_h], fill=(0xDD, 0xE3, 0xE8))
    for i, qx in enumerate((40 * S, 190 * S)):
        draw.rectangle([qx, y + 50 * S, qx + 90 * S, y + 140 * S],
                       fill=(255, 255, 255))
        draw.rounded_rectangle(
            [qx - 4 * S, y + 46 * S, qx + 94 * S, y + 144 * S],
            radius=6 * S, outline=(0x4C, 0xC3, 0xC7), width=3 * S)
        draw.rounded_rectangle(
            [qx - 4 * S, y + 22 * S, qx + 30 * S, y + 46 * S],
            radius=4 * S, fill=(0x4C, 0xC3, 0xC7))
        draw.text((qx + 6 * S, y + 24 * S), str(i + 1),
                  font=font(14, bold=True), fill=CHARCOAL)
    y += photo_h
    y = text_block(draw, 16 * S, y + 12 * S,
                   "複数見つかりました。読みたいものを選んでください",
                   16, WHITE, bold=True, max_width=W - 32 * S)
    cards = [
        ("1  example-store.co.jp\n"
         "https://example-store.co.jp/campaign/spring-2026?store=tokyo",
         "QRコード"),
        ("2  4901234567894", "JAN/EAN-13"),
        ("3  Wi-Fi: HomeNetwork-5GHz-very-long-ssid-name", "QRコード"),
    ]
    probe = ImageDraw.Draw(Image.new("RGB", (10, 10)))
    cy = y + 16 * S
    for title, sub in cards:
        inner = W - 32 * S - 32 * S
        title_lines = wrap(probe, title, font(18, bold=True), inner)
        h = (14 * S + len(title_lines) * round(18 * S * FS * 1.35)
             + round(13 * S * FS * 1.35) + 14 * S)
        # Choice cards use the dark palette surface (v1.5).
        draw.rounded_rectangle(
            [16 * S, cy, W - 16 * S, cy + h], radius=11 * S,
            fill=(0x1C, 0x1F, 0x24), outline=(0x3A, 0x41, 0x4A),
            width=S)
        ty = cy + 14 * S
        for line in title_lines:
            draw.text((32 * S, ty), line, font=font(18, bold=True),
                      fill=(0xF2, 0xF4, 0xF6))
            ty += round(18 * S * FS * 1.35)
        draw.text((32 * S, ty), sub, font=font(13),
                  fill=(0xAD, 0xB5, 0xBD))
        cy += h + 10 * S
    # 読み直す camera button.
    draw.rounded_rectangle([16 * S, cy + 4 * S, 116 * S, cy + 52 * S],
                           radius=10 * S, fill=CHARCOAL_CELL)
    fnt = font(15)
    tw = draw.textlength("読み直す", font=fnt)
    draw.text((16 * S + (100 * S - tw) / 2, cy + 14 * S), "読み直す",
              font=fnt, fill=(255, 255, 255))
    img.crop((0, 0, W, cy + 68 * S)).save(
        os.path.join(OUT, "scan-320-font13.png"))
    print("wrote preview/scan-320-font13.png")


def main():
    global SUFFIX
    os.makedirs(OUT, exist_ok=True)
    home_preview()
    result_preview()
    result_jan_preview()
    widget_preview()
    widget_config_preview()
    scan_preview()
    # Dark palette pass (home / result / widget-config).
    saved = {k: globals()[k] for k in DARK}
    globals().update(DARK)
    SUFFIX = "-dark"
    try:
        home_preview()
        result_preview()
        result_jan_preview()
        widget_config_preview()
    finally:
        globals().update(saved)
        SUFFIX = ""


if __name__ == "__main__":
    main()
