#!/usr/bin/env python3
"""
노션 `📥 Raw > 11` 에서 받은 솔이·여울이 아이콘 스크린샷을 앱 리소스로 다듬습니다.

원본은 피클 앱 대화창의 **원형 아바타**를 캡처한 JPEG 입니다.
  - 원 밖은 화면 배경(#121212)이고, 원 안쪽은 **흰 원형 배경** 위에 캐릭터가 얹혀 있습니다.
  - v1.2.14 는 원(흰 테두리)만 남기고 원 밖을 지웠습니다 → 36dp 버튼에 흰 원판이 그대로 보였습니다.
  - v1.2.15: 원 안쪽의 **흰 원형 배경까지 모두 투명하게** 지우고, 남은 캐릭터(ㅍ·ㄹ)의 경계 상자를
    원본 비율 그대로 192×192 캔버스에 꽉 차게 그립니다.

지우는 방법:
  ① 흰 원을 찾습니다(원 밖 배경과 구분되는 밝은 테두리).
  ② 원 안에서 **원 가장자리와 이어진 흰색 영역만** flood fill 로 지웁니다.
     → 눈 안쪽의 흰 점(하이라이트)은 검은 눈동자에 둘러싸여 바깥과 이어지지 않으므로 살아남습니다.
  ③ 남은 캐릭터 경계는 흰 배경과 섞인 픽셀이라, 알파(덮인 정도)를 구해 흰색을 걷어 냅니다(색 번짐 방지).
  ④ 캐릭터 경계 상자를 원본 비율로 192px 에 꽉 채웁니다(가로/세로 중 긴 쪽 = 192).

사용: python3 tools/make_pickle_icons.py <솔이.jpg> <여울.jpg>
결과: app/src/main/res/drawable-nodpi/ic_pickle_sol.png, ic_pickle_yeoul.png
"""
import sys
from collections import deque

import numpy as np
from PIL import Image

OUT_SIZE = 192          # 36dp 버튼을 xxhdpi(108px)로 그려도 넉넉한 크기
WHITE_MIN = 205         # 흰 배경으로 볼 최소 밝기(가장 어두운 채널)
WHITE_SAT = 30          # 흰 배경으로 볼 최대 채도(max-min)
DARK_MAX = 80           # 원 밖(#121212) 배경으로 볼 최대 밝기


def find_circle(rgb):
    """흰 원 테두리 픽셀들의 경계 상자로 원의 중심·반지름을 구합니다."""
    h, w, _ = rgb.shape
    bright = rgb.min(axis=2) >= 235
    ys, xs = np.nonzero(bright)
    if len(xs) == 0:
        raise SystemExit("흰 원을 찾지 못했습니다")
    left, right = int(xs.min()), int(xs.max())
    top, bottom = int(ys.min()), int(ys.max())
    cx = (left + right + 1) / 2.0
    cy = (top + bottom + 1) / 2.0
    radius = ((right - left + 1) + (bottom - top + 1)) / 4.0
    return cx, cy, radius


def flood_remove_white(rgb, cx, cy, radius):
    """원 안에서 원 가장자리와 이어진 흰 영역만 지운 '캐릭터 마스크'를 만듭니다."""
    h, w, _ = rgb.shape
    mn = rgb.min(axis=2)
    mx = rgb.max(axis=2)
    white = (mn >= WHITE_MIN) & ((mx - mn) <= WHITE_SAT)

    yy, xx = np.mgrid[0:h, 0:w]
    inside_circle = ((xx + 0.5 - cx) ** 2 + (yy + 0.5 - cy) ** 2) <= (radius - 1.0) ** 2

    remove = np.zeros((h, w), dtype=bool)
    queue = deque()
    # 원 가장자리 바로 안쪽의 흰 픽셀에서 시작합니다.
    edge = inside_circle & white
    # 테두리(원 둘레 근처)에 닿은 흰 픽셀만 씨앗으로 삼습니다.
    ring_inner = ((xx + 0.5 - cx) ** 2 + (yy + 0.5 - cy) ** 2) >= (radius - 4.0) ** 2
    seeds = np.nonzero(edge & ring_inner)
    for y, x in zip(seeds[0].tolist(), seeds[1].tolist()):
        if not remove[y, x]:
            remove[y, x] = True
            queue.append((y, x))

    while queue:
        y, x = queue.popleft()
        for ny, nx in ((y - 1, x), (y + 1, x), (y, x - 1), (y, x + 1)):
            if 0 <= ny < h and 0 <= nx < w and not remove[ny, nx]:
                if inside_circle[ny, nx] and white[ny, nx]:
                    remove[ny, nx] = True
                    queue.append((ny, nx))

    # 원 밖은 모두 투명, 원 안에서 지워지지 않은 것이 캐릭터입니다.
    character = inside_circle & ~remove
    # 캐릭터가 아닌 잔티끌(작은 섬)은 버립니다 — 가장 큰 덩어리만 남깁니다.
    character = largest_component(character)
    return character


def largest_component(mask):
    """4-연결로 가장 큰 덩어리만 남기고, 그 안의 구멍(눈)은 그대로 둡니다."""
    h, w = mask.shape
    seen = np.zeros((h, w), dtype=bool)
    best = None
    best_size = 0
    for y in range(h):
        for x in range(w):
            if not mask[y, x] or seen[y, x]:
                continue
            comp = []
            queue = deque([(y, x)])
            seen[y, x] = True
            while queue:
                cy2, cx2 = queue.popleft()
                comp.append((cy2, cx2))
                for ny, nx in ((cy2 - 1, cx2), (cy2 + 1, cx2), (cy2, cx2 - 1), (cy2, cx2 + 1)):
                    if 0 <= ny < h and 0 <= nx < w and mask[ny, nx] and not seen[ny, nx]:
                        seen[ny, nx] = True
                        queue.append((ny, nx))
            if len(comp) > best_size:
                best_size = len(comp)
                best = comp
    out = np.zeros((h, w), dtype=bool)
    if best:
        ys = [p[0] for p in best]
        xs = [p[1] for p in best]
        out[ys, xs] = True
    return out


def fill_holes(mask):
    """캐릭터 안쪽의 구멍(검은 눈동자·흰 하이라이트)을 캐릭터로 채웁니다."""
    h, w = mask.shape
    outside = np.zeros((h, w), dtype=bool)
    queue = deque()
    for x in range(w):
        for y in (0, h - 1):
            if not mask[y, x] and not outside[y, x]:
                outside[y, x] = True
                queue.append((y, x))
    for y in range(h):
        for x in (0, w - 1):
            if not mask[y, x] and not outside[y, x]:
                outside[y, x] = True
                queue.append((y, x))
    while queue:
        y, x = queue.popleft()
        for ny, nx in ((y - 1, x), (y + 1, x), (y, x - 1), (y, x + 1)):
            if 0 <= ny < h and 0 <= nx < w and not mask[ny, nx] and not outside[ny, nx]:
                outside[ny, nx] = True
                queue.append((ny, nx))
    return ~outside


def smooth_alpha(mask, up=4, blur=1.2):
    """마스크를 크게 키워 살짝 흐리게 만든 뒤 줄여 부드러운 알파(0~1)를 만듭니다."""
    from PIL import ImageFilter

    m = Image.fromarray((mask * 255).astype(np.uint8), mode="L")
    big = m.resize((mask.shape[1] * up, mask.shape[0] * up), Image.NEAREST)
    big = big.filter(ImageFilter.GaussianBlur(radius=blur * up / 4.0))
    small = big.resize((mask.shape[1], mask.shape[0]), Image.LANCZOS)
    return np.asarray(small).astype(np.float32) / 255.0


def build(rgb, cx, cy, radius):
    character = flood_remove_white(rgb, cx, cy, radius)
    solid = fill_holes(character)
    alpha = smooth_alpha(solid)
    # 캐릭터 바깥으로 번진 알파는 잘라 냅니다(그림자·번짐 방지).
    alpha = np.where(character | solid, alpha, 0.0)

    # 흰 배경과 섞인 가장자리 색에서 흰색을 걷어 냅니다: obs = a*C + (1-a)*255
    rgb_f = rgb.astype(np.float32)
    a = np.clip(alpha, 0.0, 1.0)[..., None]
    color = np.where(
        a > 0.02,
        (rgb_f - (1.0 - a) * 255.0) / np.maximum(a, 0.02),
        rgb_f,
    )
    color = np.clip(color, 0, 255)

    rgba = np.dstack([color, alpha * 255.0]).astype(np.uint8)

    ys, xs = np.nonzero(alpha > 0.06)
    if len(xs) == 0:
        raise SystemExit("캐릭터를 찾지 못했습니다")
    box = (int(xs.min()), int(ys.min()), int(xs.max()) + 1, int(ys.max()) + 1)
    cropped = rgba[box[1]:box[3], box[0]:box[2]]
    ch, cw = cropped.shape[0], cropped.shape[1]
    scale = OUT_SIZE / float(max(cw, ch))
    new_w = max(1, int(round(cw * scale)))
    new_h = max(1, int(round(ch * scale)))

    # 알파를 미리 곱해(프리멀티플라이) 줄여야 가장자리에 어두운/흰 테가 생기지 않습니다.
    src = Image.fromarray(cropped, mode="RGBA")
    src = src.convert("RGBa")
    resized = src.resize((new_w, new_h), Image.LANCZOS).convert("RGBA")

    canvas = Image.new("RGBA", (OUT_SIZE, OUT_SIZE), (0, 0, 0, 0))
    canvas.paste(resized, ((OUT_SIZE - new_w) // 2, (OUT_SIZE - new_h) // 2))
    return canvas, box


def main():
    if len(sys.argv) < 3:
        raise SystemExit(__doc__)
    targets = [
        (sys.argv[1], "app/src/main/res/drawable-nodpi/ic_pickle_sol.png"),
        (sys.argv[2], "app/src/main/res/drawable-nodpi/ic_pickle_yeoul.png"),
    ]
    for src, dst in targets:
        im = Image.open(src).convert("RGB")
        rgb = np.asarray(im).astype(np.int32)
        cx, cy, radius = find_circle(rgb)
        out, box = build(rgb, cx, cy, radius)
        out.save(dst, optimize=True)
        print(f"{src} -> {dst}  (center={cx:.1f},{cy:.1f} r={radius:.1f}) character box={box} {out.size}")


if __name__ == "__main__":
    main()
