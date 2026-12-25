#!/usr/bin/env python3
"""Regenerate docs/readme/downloads.svg and the README download total.

Counts come from the GitHub Releases API. The total includes every
release asset; each bar counts APK downloads across all builds
(stable + beta, all variants) of one version.
"""
import json, os, re, urllib.request
from collections import OrderedDict

REPO = os.environ.get("GITHUB_REPOSITORY", "spidertox/Intelli")
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

def fetch_releases():
    releases, page = [], 1
    while True:
        req = urllib.request.Request(
            f"https://api.github.com/repos/{REPO}/releases?per_page=100&page={page}",
            headers={"Accept": "application/vnd.github+json",
                     **({"Authorization": f"Bearer {os.environ['GITHUB_TOKEN']}"}
                        if os.environ.get("GITHUB_TOKEN") else {})})
        batch = json.load(urllib.request.urlopen(req))
        releases += batch
        if len(batch) < 100:
            return releases
        page += 1

def version_key(tag):
    m = re.match(r"v(\d+)\.(\d+)\.(\d+)", tag)
    return tuple(int(x) for x in m.groups()) if m else None

def collect(releases):
    total, per_version = 0, {}
    for rel in releases:
        for asset in rel["assets"]:
            total += asset["download_count"]
            key = version_key(rel["tag_name"])
            if key and asset["name"].lower().endswith(".apk"):
                per_version[key] = per_version.get(key, 0) + asset["download_count"]
    return total, OrderedDict(sorted(per_version.items()))

def svg(total, per_version):
    items = list(per_version.items())
    peak = max(v for _, v in items) or 1
    bw, gap, left, top, chart_h = 44, 14, 24, 64, 180
    width = left * 2 + len(items) * bw + (len(items) - 1) * gap
    height = top + chart_h + 44
    parts = [f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" '
             f'viewBox="0 0 {width} {height}" role="img" '
             f'aria-label="Intelli APK downloads by version, {total} total downloads">',
             '<style>text{font-family:Inter,system-ui,sans-serif}'
             '.t{font-size:17px;font-weight:700;fill:#e8e6f5}'
             '.s{font-size:11px;fill:#9a94b8}.v{font-size:11px;font-weight:600;fill:#b6ff3b}'
             '.x{font-size:10px;fill:#9a94b8}</style>',
             f'<rect width="{width}" height="{height}" rx="14" fill="#0a0810"/>',
             f'<text x="{left}" y="30" class="t">{total:,} downloads</text>',
             f'<text x="{left}" y="48" class="s">APK downloads per version, all builds</text>']
    for i, ((a, b, c), value) in enumerate(items):
        x = left + i * (bw + gap)
        h = max(3, round(chart_h * value / peak))
        y = top + chart_h - h
        parts += [f'<rect x="{x}" y="{y}" width="{bw}" height="{h}" rx="5" fill="#5b21b6"/>',
                  f'<rect x="{x}" y="{y}" width="{bw}" height="4" rx="2" fill="#b6ff3b"/>',
                  f'<text x="{x + bw/2}" y="{y - 6}" text-anchor="middle" class="v">{value}</text>',
                  f'<text x="{x + bw/2}" y="{top + chart_h + 18}" text-anchor="middle" class="x">{a}.{b}.{c}</text>']
    parts.append('</svg>')
    return "\n".join(parts) + "\n"

def main():
    total, per_version = collect(fetch_releases())
    out = os.path.join(ROOT, "docs/readme/downloads.svg")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w") as f:
        f.write(svg(total, per_version))
    readme = os.path.join(ROOT, "README.md")
    text = open(readme).read()
    text = re.sub(r"(<!-- downloads-total -->).*?(<!-- /downloads-total -->)",
                  rf"\g<1>{total:,}\g<2>", text, flags=re.S)
    open(readme, "w").write(text)
    print(f"total={total} versions={dict(per_version)}")

if __name__ == "__main__":
    main()
