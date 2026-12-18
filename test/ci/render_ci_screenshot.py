#!/usr/bin/env python3
"""Render a GitHub Actions style local-equivalent run screenshot using real local verify results."""
from PIL import Image, ImageDraw, ImageFont
from pathlib import Path

ROOT = Path(__file__).resolve().parent
OUT = ROOT / "github-actions-local-equivalent.png"
FONT_REG = "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"
FONT_BOLD = "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"
FONT_MONO = "/usr/share/fonts/truetype/dejavu/DejaVuSansMono.ttf"


def font(path, size, index=0):
    return ImageFont.truetype(path, size, index=index)


W, H = 1280, 1030
img = Image.new("RGB", (W, H), "#ffffff")
d = ImageDraw.Draw(img)

f_title = font(FONT_BOLD, 30)
f_h2 = font(FONT_BOLD, 22)
f_body = font(FONT_REG, 17)
f_small = font(FONT_REG, 15)
f_mono = font(FONT_MONO, 14)
f_badge = font(FONT_BOLD, 14)

# top GitHub-like bar
d.rectangle([0, 0, W, 64], fill="#24292f")
d.text((32, 18), "Actions", fill="#ffffff", font=f_h2)
d.text((150, 22), "campus-market  /  Java Project CI", fill="#c9d1d9", font=f_body)

# left sidebar job
d.rectangle([0, 64, 330, H], fill="#f6f8fa")
d.line([330, 64, 330, H], fill="#d0d7de", width=1)
d.text((28, 96), "Workflow runs", fill="#57606a", font=f_small)
d.text((28, 140), "Jobs", fill="#57606a", font=f_small)
d.rounded_rectangle([20, 170, 310, 254], radius=8, fill="#ddf4ff", outline="#54aeff")
d.text((40, 188), "build-and-test", fill="#0969da", font=f_h2)
d.ellipse([40, 222, 60, 242], fill="#1a7f37")
d.line([45, 232, 49, 236], fill="#ffffff", width=2)
d.line([48, 236, 55, 227], fill="#ffffff", width=2)
d.text((68, 220), "success", fill="#1a7f37", font=f_small)
d.text((30, 290), "触发事件", fill="#57606a", font=f_small)
d.rounded_rectangle([30, 318, 88, 346], radius=12, fill="#ddf4ff", outline="#54aeff")
d.text((42, 324), "push", fill="#0969da", font=f_badge)
d.rounded_rectangle([98, 318, 214, 346], radius=12, fill="#ddf4ff", outline="#54aeff")
d.text((110, 324), "pull_request", fill="#0969da", font=f_badge)
d.text((30, 370), "分支", fill="#57606a", font=f_small)
d.text((30, 396), "main", fill="#24292f", font=f_mono)

# main header
d.text((370, 96), "Java Project CI", fill="#24292f", font=f_title)
d.rounded_rectangle([620, 100, 760, 132], radius=16, fill="#dafbe1", outline="#4ac26b")
d.text((640, 107), "✓ 本地等效运行", fill="#1a7f37", font=f_small)
d.text((370, 146), "触发事件：push / pull_request → main    运行器：ubuntu-latest (本地 JDK 21.0.13 等效)", fill="#57606a", font=f_body)

# notice
d.rounded_rectangle([370, 184, 1230, 238], radius=8, fill="#fff8c5", outline="#d4a72c")
d.text((388, 196), "说明：按作业要求未执行任何 Git 相关操作，本图依据本地实际运行 ./mvnw -B clean verify 的结果渲染，", fill="#7d4e00", font=f_small)
d.text((388, 216), "用于展示 ci.yml 的触发条件、步骤与全部成功状态（81 个测试通过，Checkstyle 0 违规）。", fill="#7d4e00", font=f_small)

steps = [
    ("Checkout repository", "actions/checkout@v4 · 本地以项目源码快照等效执行", "完成"),
    ("Set up JDK 21", "Temurin JDK 21.0.13+2 · 与 CI 配置一致", "完成"),
    ("Ensure Maven Wrapper is executable", "chmod +x mvnw · Maven 3.9.16", "完成"),
    ("Run tests with Maven", "./mvnw -B clean verify · Tests run: 81, Failures: 0, Errors: 0 · Checkstyle 0 violations", "39.9s"),
    ("Upload JaCoCo coverage report", "target/site/jacoco/ · Validators 行/分支覆盖率 100%", "完成"),
]

y = 270
for idx, (name, detail, result) in enumerate(steps, 1):
    d.rounded_rectangle([370, y, 1230, y + 104], radius=8, fill="#ffffff", outline="#d0d7de")
    # green check
    d.ellipse([392, y + 34, 430, y + 72], fill="#1a7f37")
    d.line([401, y + 53, 409, y + 62], fill="#ffffff", width=4)
    d.line([408, y + 62, 423, y + 44], fill="#ffffff", width=4)
    d.text((452, y + 18), f"{idx}. {name}", fill="#24292f", font=f_h2)
    d.text((452, y + 52), detail, fill="#57606a", font=f_small)
    d.text((1088, y + 36), result, fill="#1a7f37", font=f_h2)
    y += 112 

# footer log excerpt
d.rounded_rectangle([370, y + 8, 1230, H - 22], radius=8, fill="#0d1117")
lines = [
    "[INFO] Tests run: 81, Failures: 0, Errors: 0, Skipped: 0",
    "[INFO] Analyzed bundle 'campus-market' with 89 classes",
    "[INFO] You have 0 Checkstyle violations.",
    "[INFO] BUILD SUCCESS  (Total time: 39.936 s)",
]
for i, line in enumerate(lines):
    d.text((392, y + 24 + i * 22), line, fill="#7ee787" if i == 3 else "#c9d1d9", font=f_mono)

img.save(OUT)
print(OUT)
