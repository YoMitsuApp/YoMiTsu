#!/usr/bin/env python3
"""Stamp exact version, SHA-256 digests, and AltStore metadata from a live GitHub Release."""
import argparse
import json
import re
import subprocess
from pathlib import Path


def parse_sums(text: str) -> dict[str, str]:
    sums: dict[str, str] = {}
    for line in text.splitlines():
        parts = line.strip().split()
        if len(parts) == 2 and re.fullmatch(r"[0-9a-fA-F]{64}", parts[0]):
            sums[parts[1].lstrip("*")] = parts[0].lower()
    return sums


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("--tag", required=True, help="Release tag, e.g. v5.3.0")
    ap.add_argument("--repo", default="YoMitsuApp/YoMiTsu")
    ap.add_argument("--yomitsu-dir", default="/home/avanonex/Downloads/nm/YoMiTsu")
    ap.add_argument("--site-dir", default="/home/avanonex/Downloads/nm/oneshadowak.github.io")
    ap.add_argument("--sums-file", default="")
    ap.add_argument("--date", default="2026-12-28")
    ap.add_argument("--notes", default="See full release notes on GitHub Releases.")
    args = ap.parse_args()

    ver = args.tag.lstrip("v")
    raw = subprocess.check_output(
        ["gh", "release", "view", args.tag, "--repo", args.repo, "--json", "assets,publishedAt"],
        text=True,
    )
    meta = json.loads(raw)
    assets = {a["name"]: a for a in meta.get("assets", [])}
    date = (meta.get("publishedAt") or args.date)[:10]

    if args.sums_file:
        sums = parse_sums(Path(args.sums_file).read_text(encoding="utf-8"))
    else:
        sums = {
            name: a["digest"].removeprefix("sha256:").lower()
            for name, a in assets.items()
            if name.startswith("YoMiTsu-") and a.get("digest", "").startswith("sha256:")
        }

    root = Path(args.yomitsu_dir)
    linux_sha = sums[f"YoMiTsu-linux-x64-v{ver}.tar.gz"]
    win_msi_sha = sums[f"YoMiTsu-windows-x64-v{ver}.msi"].upper()
    win_zip_sha = sums[f"YoMiTsu-windows-x64-v{ver}.zip"]
    mac_dmg_sha = sums[f"YoMiTsu-macos-arm64-v{ver}.dmg"]

    # 1. AUR PKGBUILD + .SRCINFO
    pkgbuild = root / "packaging/aur/PKGBUILD"
    txt = pkgbuild.read_text(encoding="utf-8")
    txt = re.sub(r"^pkgver=.*$", f"pkgver={ver}", txt, flags=re.M)
    txt = re.sub(r"sha256sums=\('[^']+'", f"sha256sums=('{linux_sha}'", txt, count=1)
    pkgbuild.write_text(txt, encoding="utf-8")

    srcinfo = root / "packaging/aur/.SRCINFO"
    st = srcinfo.read_text(encoding="utf-8")
    st = re.sub(r"^\tpkgver = .*$", f"\tpkgver = {ver}", st, flags=re.M)
    st = re.sub(r"yomitsu-bin-[^:]+::https://github.com/YoMitsuApp/YoMiTsu/releases/download/v[^/]+/YoMiTsu-linux-x64-v[^.\n]+\.tar\.gz",
                f"yomitsu-bin-{ver}.tar.gz::https://github.com/YoMitsuApp/YoMiTsu/releases/download/v{ver}/YoMiTsu-linux-x64-v{ver}.tar.gz", st)
    st = re.sub(r"^\tsha256sums = [0-9a-fA-F]{64}$", f"\tsha256sums = {linux_sha}", st, count=1, flags=re.M)
    srcinfo.write_text(st, encoding="utf-8")

    # 2. Winget YAML
    winget = root / "packaging/winget/YoMitsuApp.YoMiTsu.yaml"
    wt = winget.read_text(encoding="utf-8")
    wt = re.sub(r"^PackageVersion: .*$", f"PackageVersion: {ver}", wt, flags=re.M)
    wt = re.sub(r"releases/tag/v[^\s]+", f"releases/tag/v{ver}", wt)
    wt = re.sub(r"releases/download/v[^/]+/YoMiTsu-windows-x64-v[^\s]+\.msi",
                f"releases/download/v{ver}/YoMiTsu-windows-x64-v{ver}.msi", wt)
    wt = re.sub(r"InstallerSha256: [0-9a-fA-F]{64}", f"InstallerSha256: {win_msi_sha}", wt)
    winget.write_text(wt, encoding="utf-8")

    # 3. Scoop JSON
    scoop = root / "packaging/scoop/yomitsu.json"
    sj = json.loads(scoop.read_text(encoding="utf-8"))
    sj["version"] = ver
    sj["architecture"]["64bit"]["url"] = f"https://github.com/YoMitsuApp/YoMiTsu/releases/download/v{ver}/YoMiTsu-windows-x64-v{ver}.zip"
    sj["architecture"]["64bit"]["hash"] = win_zip_sha
    scoop.write_text(json.dumps(sj, indent=2) + "\n", encoding="utf-8")

    # 4. Homebrew Cask
    cask = root / "packaging/homebrew/Casks/yomitsu.rb"
    ct = cask.read_text(encoding="utf-8")
    ct = re.sub(r'version "[^"]+"', f'version "{ver}"', ct, count=1)
    ct = re.sub(r'sha256 "[^"]+"', f'sha256 "{mac_dmg_sha}"', ct, count=1)
    cask.write_text(ct, encoding="utf-8")

    # 5. AltStore / SideStore feed
    ipa_name = f"YoMiTsu-ios-ipados-v{ver}.ipa"
    alt_path = Path(args.site_dir) / "altstore-source.json"
    if alt_path.exists() and ipa_name in assets:
        alt = json.loads(alt_path.read_text(encoding="utf-8"))
        versions = alt["apps"][0]["versions"]
        entry = {
            "version": ver,
            "date": date,
            "localizedDescription": args.notes,
            "downloadURL": f"https://github.com/{args.repo}/releases/download/v{ver}/{ipa_name}",
            "size": int(assets[ipa_name]["size"]),
            "minOSVersion": "16.0",
        }
        alt["apps"][0]["versions"] = [entry] + [v for v in versions if v.get("version") != ver]
        alt_path.write_text(json.dumps(alt, indent=2) + "\n", encoding="utf-8")
        print(f"Updated {alt_path} with {ipa_name} ({entry['size']} bytes)")

    print(f"Stamped packaging manifests for v{ver}: linux={linux_sha[:12]} win_msi={win_msi_sha[:12]} win_zip={win_zip_sha[:12]} mac={mac_dmg_sha[:12]}")


if __name__ == "__main__":
    main()
