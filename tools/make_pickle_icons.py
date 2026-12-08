#!/usr/bin/env python3
"""
노션 `📥 Raw > 11` 에서 받은 솔이·여울이 아이콘 스크린샷을 앱 리소스로 다듬습니다.

원본은 피클 앱 대화창의 **원형 아바타**를 캡처한 JPEG 입니다.
  - 원 밖은 화면 배경(#121212)이라 그대로 쓰면 네 모서리에 검정 사각형이 남습니다.
  - 그래서 ① 원(흰 테두리)을 찾아 ② 원 밖을 투명하게 지우고 ③ 원에 꼭 맞게 잘라
    ④ 정사각형 PNG 로 저장합니다. (v1.2.14)

사용: python3 tools/make_pickle_icons.py <솔이.jpg> <여울.jpg>
결과: app/src/main/res/drawable-nodpi/ic_pickle_sol.png, ic_pickle_yeoul.png
"""
import sys
from PIL import Image

OUT_SIZE = 192          # 36dp 버튼을 xxhdpi(108px)로 그려도 넉넉한 크기
SUPERSAMPLE = 4         # 원 테두리 안티에일리어싱용
WHITE = 200             # 흰 테두리로 볼 밝기 기준


def find_circle(im):
    """흰 테두리 픽셀들의 경계 상자로 원의 중심·반지름을 구합니다."""
    w, h = im.size
    px = im.load()
    left, top, right, bottom = w, h, -1, -1
    for y in range(h):
        for x in range(w):
            r, g, b = px[x, y][:3]
            if r >= WHITE and g >= WHITE and b >= WHITE:
                if x < left:
                    left = x
                if x > right:
                    right = x
                if y < top:
                    top = y
                if y > bottom:
                    bottom = y
    if right < 0:
        raise SystemExit("흰 원을 찾지 못했습니다")
    cx = (left + right + 1) / 2.0
    cy = (top + bottom + 1) / 2.0
    radius = ((right - left + 1) + (bottom - top + 1)) / 4.0
    return cx, cy, radius


def cut_circle(im, cx, cy, radius):
    """원 안쪽만 남기고(밖은 투명) 원에 꼭 맞게 잘라 정사각형으로 만듭니다."""
    side = int(round(radius * 2))
    left = int(round(cx - radius))
    top = int(round(cy - radius))

    # 원 밖을 투명하게: 4배로 키운 마스크에 원을 그린 뒤 줄여 부드러운 테두리를 만듭니다.
    mask = Image.new("L", (side * SUPERSAMPLE, side * SUPERSAMPLE), 0)
    from PIL import ImageDraw

    draw = ImageDraw.Draw(mask)
    scale = float(SUPERSAMPLE)
    # 원 테두리 픽셀은 흰 원과 검은 배경이 섞여 있어, 반지름을 1px 안쪽으로 잡아 검은 테를 남기지 않습니다.
    inner = (radius - 1.0) * scale
    center = (side * SUPERSAMPLE) / 2.0
    draw.ellipse(
        [center - inner, center - inner, center + inner, center + inner],
        fill=255,
    )
    mask = mask.resize((side, side), Image.LANCZOS)

    crop = im.crop((left, top, left + side, top + side)).convert("RGBA")
    crop.putalpha(mask)
    return crop.resize((OUT_SIZE, OUT_SIZE), Image.LANCZOS)


def main():
    if len(sys.argv) < 3:
        raise SystemExit(__doc__)
    targets = [
        (sys.argv[1], "app/src/main/res/drawable-nodpi/ic_pickle_sol.png"),
        (sys.argv[2], "app/src/main/res/drawable-nodpi/ic_pickle_yeoul.png"),
    ]
    for src, dst in targets:
        im = Image.open(src).convert("RGB")
        cx, cy, radius = find_circle(im)
        out = cut_circle(im, cx, cy, radius)
        out.save(dst, optimize=True)
        print(f"{src} -> {dst}  (center={cx:.1f},{cy:.1f} r={radius:.1f}) {out.size}")


if __name__ == "__main__":
    main()
