#!/usr/bin/env python3
"""启动图标流水线：从一张源图生成各密度启动图，并可校验产物是否齐备。

路径全部按脚本所在仓库解析（不再写死某台机器的绝对路径），换电脑 / CI 也能直接跑。

用法：
    python generate_icons.py            # 生成（会覆盖现有 mipmap 里的启动图）
    python generate_icons.py --check    # 只校验：尺寸是否正确、三张图是否齐备，不写文件

依赖：Pillow（pip install pillow）
"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

try:
    from PIL import Image
except ImportError:  # 给出可执行的提示，而不是抛一屏 traceback
    print("缺少 Pillow：pip install pillow", file=sys.stderr)
    raise SystemExit(1)

REPO_ROOT = Path(__file__).resolve().parent
DEFAULT_SOURCE = REPO_ROOT / "tools" / "icon_source.png"
DEFAULT_RES = REPO_ROOT / "app" / "src" / "main" / "res"

# 自适应图标前景是 108dp，传统图标是 48dp；两者尺寸不同，不能都按 108dp 生成
FOREGROUND_SIZES = {
    "mdpi": 108,
    "hdpi": 162,
    "xhdpi": 216,
    "xxhdpi": 324,
    "xxxhdpi": 432,
}

LEGACY_SIZES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}

OUTPUT_SPECS = {
    "ic_launcher_foreground.png": FOREGROUND_SIZES,
    "ic_launcher.png": LEGACY_SIZES,
    "ic_launcher_round.png": LEGACY_SIZES,
}


def display(path: Path) -> str:
    """仓库内路径显示为相对路径；临时输出目录则原样显示。"""
    try:
        return str(path.relative_to(REPO_ROOT))
    except ValueError:
        return str(path)


def generate(source: Path, res: Path) -> int:
    if not source.exists():
        print(f"找不到源图：{source}", file=sys.stderr)
        return 1
    img = Image.open(source)
    print(f"源图片尺寸: {img.size}")

    for name, sizes in OUTPUT_SPECS.items():
        for density, size in sizes.items():
            mipmap_dir = res / f"mipmap-{density}"
            mipmap_dir.mkdir(parents=True, exist_ok=True)
            resized = img.resize((size, size), Image.Resampling.LANCZOS)
            target = mipmap_dir / name
            resized.save(target, "PNG", optimize=True)
            print(f"生成 {display(target)} ({size}x{size})")

    print("完成！")
    return 0


def check(res: Path) -> int:
    """校验产物：文件存在、尺寸等于该图标应有值；返回失败项数量。"""
    failures = 0
    for name, sizes in OUTPUT_SPECS.items():
        for density, size in sizes.items():
            target = res / f"mipmap-{density}" / name
            if not target.exists():
                print(f"缺失 {display(target)}")
                failures += 1
                continue
            with Image.open(target) as img:
                if img.size != (size, size):
                    print(f"尺寸不符 {display(target)}：{img.size}，应为 {(size, size)}")
                    failures += 1
    if failures == 0:
        print(f"图标齐备：{len(OUTPUT_SPECS)} 类 × {len(FOREGROUND_SIZES)} 个密度")
    return failures


def main() -> int:
    parser = argparse.ArgumentParser(description="i记启动图标流水线")
    parser.add_argument("--source", type=Path, default=DEFAULT_SOURCE, help="源图（默认 tools/icon_source.png）")
    parser.add_argument("--res", type=Path, default=DEFAULT_RES, help="res 目录（默认 app/src/main/res）")
    parser.add_argument("--check", action="store_true", help="只校验现有产物，不写文件")
    args = parser.parse_args()

    if args.check:
        return 1 if check(args.res) else 0
    return generate(args.source, args.res)


if __name__ == "__main__":
    raise SystemExit(main())
