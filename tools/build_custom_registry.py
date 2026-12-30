#!/usr/bin/env python3
"""
Standalone Python 3 (stdlib-only) CLI generator for YoMiTsu RemoteRegistryManifest JSON files.

Inspects raw HTML/JSON fetched from one or more site URLs (or local fixture files via --file / file://)
and outputs a ready-to-import RemoteRegistryManifest JSON matching
`io.github.yomitsuapp.parsers.registry.RemoteRegistryManifest`.

Usage:
    python3 tools/build_custom_registry.py https://example.org/ --nsfw
    python3 tools/build_custom_registry.py --file ./fixtures/wp.html --base-url https://wp.example.test --id SYNTH_WP --name "Synthetic WP"
    python3 tools/build_custom_registry.py --file ./fixtures/api.json --base-url https://api.example.test --no-nsfw --out sources.json
"""

from __future__ import annotations

import argparse
import datetime
import html.parser
import json
import pathlib
import re
import sys
import urllib.parse
import urllib.request
from typing import Any, Dict, List, Optional, Tuple


USER_AGENT = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
    "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
)


class _SimpleDomNode:
    def __init__(self, tag: str, attrs: Dict[str, str], parent: Optional["_SimpleDomNode"] = None) -> None:
        self.tag = tag.lower()
        self.attrs = attrs
        self.parent = parent
        self.children: List["_SimpleDomNode"] = []
        self.text_parts: List[str] = []

    @property
    def classes(self) -> List[str]:
        return [c for c in self.attrs.get("class", "").split() if c]

    @property
    def text(self) -> str:
        return re.sub(r"\s+", " ", " ".join(self.text_parts)).strip()

    def iter_all(self) -> List["_SimpleDomNode"]:
        out = [self]
        for ch in self.children:
            out.extend(ch.iter_all())
        return out


class _HtmlInspector(html.parser.HTMLParser):
    VOID_TAGS = {"area", "base", "br", "col", "embed", "hr", "img", "input", "link", "meta", "param", "source", "track", "wbr"}

    def __init__(self) -> None:
        super().__init__(convert_charrefs=True)
        self.root = _SimpleDomNode("document", {})
        self._stack: List[_SimpleDomNode] = [self.root]
        self.title: str = ""
        self._in_title = False

    def handle_starttag(self, tag: str, attrs: List[Tuple[str, Optional[str]]]) -> None:
        t = tag.lower()
        if t == "title":
            self._in_title = True
        attr_map = {k.lower(): (v or "") for k, v in attrs}
        node = _SimpleDomNode(t, attr_map, self._stack[-1])
        self._stack[-1].children.append(node)
        if t not in self.VOID_TAGS:
            self._stack.append(node)

    def handle_endtag(self, tag: str) -> None:
        t = tag.lower()
        if t == "title":
            self._in_title = False
        for i in range(len(self._stack) - 1, 0, -1):
            if self._stack[i].tag == t:
                del self._stack[i:]
                break

    def handle_data(self, data: str) -> None:
        if self._in_title:
            self.title += data
        if data.strip():
            self._stack[-1].text_parts.append(data)


def _fetch_text(url: str, timeout: int = 15) -> str:
    parsed = urllib.parse.urlparse(url)
    if parsed.scheme == "file":
        return pathlib.Path(urllib.request.url2pathname(parsed.path)).read_text(encoding="utf-8", errors="replace")
    req = urllib.request.Request(
        url,
        headers={
            "User-Agent": USER_AGENT,
            "Accept": "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8",
            "Accept-Language": "en-US,en;q=0.9",
        },
    )
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        raw = resp.read()
        charset = resp.headers.get_content_charset() or "utf-8"
        return raw.decode(charset, errors="replace")


def _slug_id(base_url: str, override: Optional[str]) -> str:
    raw = override or urllib.parse.urlparse(base_url).netloc.removeprefix("www.")
    cleaned = re.sub(r"[^A-Za-z0-9]+", "_", raw).strip("_").upper()
    return (cleaned or "CUSTOM_SOURCE")[:64]


def _detect_engine_type(raw: str) -> str:
    stripped = raw.lstrip()
    if stripped.startswith("{") or stripped.startswith("["):
        try:
            json.loads(stripped)
            return "JSON_API"
        except json.JSONDecodeError:
            pass
    lower = raw.lower()
    if (
        "wp-content/" in lower
        or "admin-ajax.php" in lower
        or "dooplay_player_option" in lower
        or "doo_player_ajax" in lower
        or "toroplay" in lower
    ):
        return "WORDPRESS_AJAX"
    if "__next_data__" in lower or "application/ld+json" in lower and "/api/" in lower:
        if "article" not in lower:
            return "JSON_API"
    return "HTML_TEMPLATE"


def _infer_repeating_card_selector(nodes: List[_SimpleDomNode]) -> str:
    candidates: Dict[str, int] = {}
    for n in nodes:
        if n.tag not in {"article", "div", "li"}:
            continue
        descendants = n.iter_all()
        has_link = any(d.tag == "a" and d.attrs.get("href") for d in descendants)
        has_media_or_heading = any(d.tag in {"img", "h2", "h3", "h4"} for d in descendants)
        if not (has_link and has_media_or_heading):
            continue
        if n.classes:
            cls = n.classes[0]
            if cls.lower() not in {"row", "col", "container", "wrapper", "content", "main", "header", "footer"}:
                sel = f"{n.tag}.{cls}"
                candidates[sel] = candidates.get(sel, 0) + 1
        elif n.tag == "article":
            candidates["article"] = candidates.get("article", 0) + 1
    if not candidates:
        return "article, .item, .film_list-wrap .flw-item"
    best = max(candidates.items(), key=lambda kv: (kv[1], 1 if "." in kv[0] else 0))
    return best[0] if best[1] >= 2 else "article, .item, .film_list-wrap .flw-item"


def _infer_episode_container(nodes: List[_SimpleDomNode]) -> Tuple[str, str]:
    known = [
        ("ul.episodios", "li"),
        (".eplister", "li"),
        (".episodelist", "li"),
        (".episode-list", "li"),
        (".episodes", "a[href]"),
        (".se-a", "li"),
    ]
    for n in nodes:
        cls_set = set(n.classes)
        for sel, item_sel in known:
            if sel.startswith(".") and sel[1:] in cls_set:
                return sel, item_sel
            if sel == "ul.episodios" and n.tag == "ul" and "episodios" in cls_set:
                return sel, item_sel
    for n in nodes:
        if n.tag in {"ul", "div"} and any("episode" in c.lower() for c in n.classes):
            first_cls = next(c for c in n.classes if "episode" in c.lower())
            return f"{n.tag}.{first_cls}", "li" if n.tag == "ul" else "a[href]"
    return ".eplister, ul.episodios, .episodelist, .episode-list, .episodes", "li, a[href]"


def _infer_ajax_info(raw: str, nodes: List[_SimpleDomNode]) -> Tuple[Optional[str], Optional[str], str]:
    lower = raw.lower()
    endpoint = None
    m_ep = re.search(r"""(/wp-admin/admin-ajax\.php|https?://[^"'\s]+admin-ajax\.php)""", raw, re.IGNORECASE)
    if m_ep:
        ep = m_ep.group(1)
        endpoint = "/wp-admin/admin-ajax.php" if "admin-ajax.php" in ep.lower() else ep
    action = None
    if "doo_player_ajax" in lower:
        action = "doo_player_ajax"
    else:
        m_act = re.search(r"""["']?action["']?\s*[:=]\s*["']([a-zA-Z0-9_-]{3,40})["']""", raw)
        if m_act:
            action = m_act.group(1)
    post_attr = "data-post"
    for n in nodes:
        for attr in ("data-post", "data-id", "data-video-id", "data-movie"):
            if attr in n.attrs:
                post_attr = attr
                return endpoint, action, post_attr
    return endpoint, action, post_attr


def _infer_json_paths(raw: str) -> Dict[str, str]:
    defaults = {
        "jsonItemsPath": "items",
        "jsonTitleField": "title",
        "jsonUrlField": "url",
        "jsonCoverField": "cover",
        "jsonDescriptionField": "description",
        "jsonEpisodesPath": "episodes",
        "jsonEpisodeTitleField": "title",
        "jsonEpisodeUrlField": "url",
        "jsonStreamsPath": "streams",
        "jsonStreamUrlField": "url",
        "jsonStreamLabelField": "label",
    }
    try:
        parsed = json.loads(raw.lstrip())
    except json.JSONDecodeError:
        return defaults
    if not isinstance(parsed, dict):
        return defaults

    def find_array_path(obj: Dict[str, Any], prefix: str = "") -> Tuple[Optional[str], Optional[List[Any]]]:
        for key in ("items", "results", "data", "shows", "series", "records", "list"):
            val = obj.get(key)
            p = f"{prefix}.{key}".strip(".")
            if isinstance(val, list) and val and isinstance(val[0], dict):
                return p, val
            if isinstance(val, dict):
                nested_p, nested_arr = find_array_path(val, p)
                if nested_p:
                    return nested_p, nested_arr
        return None, None

    arr_path, arr = find_array_path(parsed)
    if arr_path and arr:
        defaults["jsonItemsPath"] = arr_path
        sample = arr[0]
        for cand in ("title", "name", "displayName"):
            if cand in sample:
                defaults["jsonTitleField"] = cand
                break
        for cand in ("url", "href", "link", "slug", "id"):
            if cand in sample:
                defaults["jsonUrlField"] = cand
                break
        for cand in ("cover", "coverUrl", "image", "thumbnail", "poster"):
            if cand in sample:
                defaults["jsonCoverField"] = cand
                break
        for cand in ("description", "synopsis", "summary"):
            if cand in sample:
                defaults["jsonDescriptionField"] = cand
                break
    return defaults


def build_site_config(
    raw: str,
    base_url: str,
    nsfw: bool = True,
    media_domain: str = "ANIME",
    override_id: Optional[str] = None,
    override_name: Optional[str] = None,
) -> Dict[str, Any]:
    parsed_url = urllib.parse.urlparse(base_url.strip().rstrip("/"))
    clean_base = f"{parsed_url.scheme}://{parsed_url.netloc}" if parsed_url.scheme in {"http", "https"} else base_url.rstrip("/")
    engine_type = _detect_engine_type(raw)

    inspector = _HtmlInspector()
    if engine_type != "JSON_API":
        inspector.feed(raw)
    nodes = inspector.root.iter_all()

    host_title = parsed_url.netloc.removeprefix("www.").split(".")[0].capitalize() or "Custom Source"
    display_name = (override_name or re.sub(r"\s+", " ", inspector.title).strip()[:48] or host_title)

    card_sel = _infer_repeating_card_selector(nodes) if engine_type != "JSON_API" else "article"
    ep_container, ep_item = _infer_episode_container(nodes) if engine_type != "JSON_API" else (".episodes", "li")
    ajax_endpoint, ajax_action, post_attr = _infer_ajax_info(raw, nodes) if engine_type == "WORDPRESS_AJAX" else (None, None, "data-post")

    server_sel = ".dooplay_player_option, .server-item, .server-list button, .server-list a, ul.list-server li, .linkserver, [data-post][data-nume]"
    for n in nodes:
        if "dooplay_player_option" in n.classes:
            server_sel = ".dooplay_player_option"
            break
        if "linkserver" in n.classes:
            server_sel = ".linkserver"
            break

    has_iframe = any(n.tag == "iframe" for n in nodes)
    iframe_sel = "iframe[src], iframe[data-src]" if has_iframe or engine_type != "JSON_API" else "iframe[src]"

    catalog_tpl = "/page/{page}/" if engine_type == "WORDPRESS_AJAX" else "/?page={page}"
    search_tpl = "/?s={query}&page={page}" if engine_type == "WORDPRESS_AJAX" else "/search?q={query}&page={page}"
    if engine_type == "JSON_API":
        catalog_tpl = "/api/shows?page={page}"
        search_tpl = "/api/shows?q={query}&page={page}"

    config: Dict[str, Any] = {
        "id": _slug_id(clean_base, override_id),
        "displayName": display_name,
        "baseUrl": clean_base,
        "locale": "en",
        "mediaDomain": media_domain.upper(),
        "isNsfw": bool(nsfw),
        "contentRating": "ADULT" if nsfw else "SAFE",
        "engineType": engine_type,
        "catalogPathTemplate": catalog_tpl,
        "searchPathTemplate": search_tpl,
        "cardSelector": card_sel,
        "cardTitleSelector": "h2, h3, .title, .tt, .name",
        "cardUrlSelector": "a[href]",
        "cardCoverSelector": "img",
        "descriptionSelector": ".entry-content p, .wp-content p, .desc, .synopsis, [itemprop=description]",
        "tagsSelector": ".genres a, .sgeneros a, .genxed a, .tags a",
        "episodeContainerSelector": ep_container,
        "episodeItemSelector": ep_item,
        "episodeTitleSelector": ".epl-title, .episodiotitle, .epl-num, a, span",
        "episodeUrlSelector": "a[href]",
        "serverTabSelector": server_sel,
        "iframeSelector": iframe_sel,
        "videoSourceSelector": "video source[src], source[src], video[src]",
        "postIdAttribute": post_attr,
        "pageSize": 24,
    }
    if ajax_endpoint:
        config["ajaxEndpoint"] = ajax_endpoint
    if ajax_action:
        config["ajaxAction"] = ajax_action
    config.update(_infer_json_paths(raw) if engine_type == "JSON_API" else {})
    return config


def main(argv: Optional[List[str]] = None) -> int:
    parser = argparse.ArgumentParser(
        description="Build a YoMiTsu RemoteRegistryManifest JSON from URLs or local HTML/JSON fixtures."
    )
    parser.add_argument("urls", nargs="*", help="One or more site URLs to fetch and analyze.")
    parser.add_argument("--file", dest="files", action="append", default=[], help="Local HTML/JSON fixture file to analyze (repeatable).")
    parser.add_argument("--base-url", dest="base_url", default=None, help="Canonical base URL to record when using --file.")
    parser.add_argument("--id", dest="source_id", default=None, help="Optional source ID override (single target).")
    parser.add_argument("--name", dest="source_name", default=None, help="Optional display name override (single target).")
    parser.add_argument("--domain", dest="media_domain", default="ANIME", help="MediaDomain (default: ANIME).")
    parser.add_argument("--nsfw", dest="nsfw", action="store_true", default=True, help="Mark generated sources isNsfw=true (default).")
    parser.add_argument("--no-nsfw", dest="nsfw", action="store_false", help="Mark generated sources isNsfw=false / SAFE.")
    parser.add_argument("--version", type=int, default=1, help="Manifest integer version.")
    parser.add_argument("--out", default=None, help="Optional output JSON file path (defaults to stdout).")
    args = parser.parse_args(argv)

    if not args.urls and not args.files:
        parser.error("Provide at least one URL or --file fixture.")

    sources: List[Dict[str, Any]] = []
    for fp in args.files:
        path = pathlib.Path(fp)
        raw = path.read_text(encoding="utf-8", errors="replace")
        base = args.base_url or f"https://{path.stem.lower()}.example.test"
        sources.append(
            build_site_config(
                raw=raw,
                base_url=base,
                nsfw=args.nsfw,
                media_domain=args.media_domain,
                override_id=args.source_id if len(args.files) == 1 and not args.urls else None,
                override_name=args.source_name if len(args.files) == 1 and not args.urls else None,
            )
        )

    for url in args.urls:
        try:
            raw = _fetch_text(url)
        except Exception as exc:
            print(f"[WARN] Failed to fetch {url}: {exc}", file=sys.stderr)
            continue
        sources.append(
            build_site_config(
                raw=raw,
                base_url=url,
                nsfw=args.nsfw,
                media_domain=args.media_domain,
                override_id=args.source_id if len(args.urls) == 1 and not args.files else None,
                override_name=args.source_name if len(args.urls) == 1 and not args.files else None,
            )
        )

    manifest: Dict[str, Any] = {
        "version": args.version,
        "updatedAt": datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "sources": sources,
    }
    output = json.dumps(manifest, indent=2, ensure_ascii=False) + "\n"
    if args.out:
        out_path = pathlib.Path(args.out)
        out_path.parent.mkdir(parents=True, exist_ok=True)
        out_path.write_text(output, encoding="utf-8")
    else:
        sys.stdout.write(output)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
