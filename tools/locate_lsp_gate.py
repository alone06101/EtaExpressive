#!/usr/bin/env python3
"""定位第三方 APK 里的付费/捐赠门禁候选类（给 eta-lsp-hook 动态规则用）。

用法:
    python3 tools/locate_lsp_gate.py <apk> [关键词...]

默认关键词：donor_access_required / donor-activation / supporter_required。
做法：jadx 反编译（--no-res）到临时目录 → 按关键词搜 java 源码 → 打印命中文件，
同时把 jadx 的合成包名（`defpackage.X`）还原成真实 dex 类名（默认包就是 `X`）。
"""
from __future__ import annotations

import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

DEFAULT_KEYWORDS = ("donor_access_required", "donor-activation", "supporter_required")


def main() -> int:
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    apk = Path(sys.argv[1]).expanduser()
    keywords = sys.argv[2:] or list(DEFAULT_KEYWORDS)
    if not apk.is_file():
        print(f"apk not found: {apk}")
        return 2
    jadx = shutil.which("jadx")
    if jadx is None:
        print("jadx not found in PATH; install it in the Linux tool environment first")
        return 2
    out_dir = Path(tempfile.mkdtemp(prefix="lsp-gate-"))
    subprocess.run(
        [jadx, "--no-res", "-d", str(out_dir), str(apk)],
        check=False,
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
    )
    sources = out_dir / "sources"
    if not sources.is_dir():
        print("jadx produced no sources")
        return 1
    hits: dict[str, list[str]] = {}
    for java in sources.rglob("*.java"):
        text = java.read_text(errors="ignore")
        matched = [k for k in keywords if k in text]
        if matched:
            rel = java.relative_to(sources).as_posix()
            if rel.startswith("defpackage/"):
                rel = rel[len("defpackage/"):]
            hits[rel] = matched
    if not hits:
        print("no keyword hit; try passing your own keywords")
        return 1
    for rel, matched in sorted(hits.items()):
        print(f"{rel}  <= {', '.join(matched)}")
    print(f"\n({len(hits)} candidate files; jadx output kept at {out_dir})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
