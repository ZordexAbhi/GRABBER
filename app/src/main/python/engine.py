"""Grabber engines: yt-dlp -> gallery-dl -> cobalt, tried one after another.

Also supports updating yt-dlp / gallery-dl at runtime from PyPI (no app update needed).
"""
import importlib
import json
import os
import re
import shutil
import sys
import time
import urllib.error
import urllib.request
import zipfile

BASE = None
PKGS = {"yt-dlp": "yt_dlp", "gallery-dl": "gallery_dl"}
ANSI = re.compile(r"\x1b\[[0-9;]*m")
UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"
SKIP_SUFFIX = (".part", ".ytdl", ".tmp", ".temp")


# ---------------------------------------------------------------- setup

def init(base_dir):
    """Called once at app start. Prefers updated copies stored in base_dir."""
    global BASE
    BASE = base_dir
    os.makedirs(BASE, exist_ok=True)
    for pkg in PKGS:
        _use_override(pkg)


def _pkg_dir(pkg):
    return os.path.join(BASE, pkg)


def _use_override(pkg):
    d = _pkg_dir(pkg)
    if os.path.isdir(d) and d not in sys.path:
        sys.path.insert(0, d)


def _purge(module):
    for name in list(sys.modules):
        if name == module or name.startswith(module + "."):
            del sys.modules[name]
    importlib.invalidate_caches()


def _msg(e):
    text = ANSI.sub("", str(e)).strip()
    if not text:
        return type(e).__name__
    return text.splitlines()[0][:220]


def _safe_name(name):
    return re.sub(r'[\\/:*?"<>|\r\n]', "_", name)[:120] or "file"


# ---------------------------------------------------------------- versions + update

def versions():
    out = {}
    try:
        from yt_dlp.version import __version__ as v
        out["yt-dlp"] = v
    except Exception:
        out["yt-dlp"] = "missing"
    try:
        from gallery_dl.version import __version__ as v
        out["gallery-dl"] = v
    except Exception:
        out["gallery-dl"] = "missing"
    return json.dumps(out)


def _http_json(url):
    req = urllib.request.Request(url, headers={"User-Agent": "Grabber"})
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.loads(r.read().decode("utf-8"))


def _fetch(url, path, cb=None):
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=60) as r, open(path, "wb") as f:
        total = int(r.headers.get("Content-Length") or 0)
        got = 0
        while True:
            chunk = r.read(65536)
            if not chunk:
                break
            f.write(chunk)
            got += len(chunk)
            if cb is not None and total:
                cb.progress(int(got * 100 / total))
    return path


def update(pkg, cb):
    """Download the newest wheel from PyPI and use it instead of the bundled copy."""
    if pkg not in PKGS:
        raise ValueError("unknown package " + pkg)
    cb.log("Checking " + pkg + "...")
    meta = _http_json("https://pypi.org/pypi/%s/json" % pkg)
    latest = meta["info"]["version"]
    current = json.loads(versions()).get(pkg)
    if current == latest:
        return json.dumps({"pkg": pkg, "updated": False, "version": latest})

    wheel = next(f for f in meta["urls"] if f["packagetype"] == "bdist_wheel")
    cb.log("Downloading %s %s..." % (pkg, latest))
    whl = os.path.join(BASE, pkg + ".whl")
    _fetch(wheel["url"], whl)

    new_dir = _pkg_dir(pkg) + ".new"
    shutil.rmtree(new_dir, ignore_errors=True)
    with zipfile.ZipFile(whl) as z:
        z.extractall(new_dir)
    os.remove(whl)

    old = _pkg_dir(pkg)
    shutil.rmtree(old, ignore_errors=True)
    os.rename(new_dir, old)
    _use_override(pkg)
    _purge(PKGS[pkg])
    cb.log("%s updated: %s -> %s" % (pkg, current, latest))
    return json.dumps({"pkg": pkg, "updated": True, "version": latest, "from": current})


# ---------------------------------------------------------------- engines

def _new_files(out_dir, before):
    found = []
    for f in sorted(os.listdir(out_dir)):
        p = os.path.join(out_dir, f)
        if f in before or not os.path.isfile(p) or f.endswith(SKIP_SUFFIX):
            continue
        found.append(p)
    return found


def _run_ytdlp(url, out_dir, cookies, cb):
    import yt_dlp

    done = []

    def hook(d):
        status = d.get("status")
        if status == "downloading":
            total = d.get("total_bytes") or d.get("total_bytes_estimate")
            if total:
                cb.progress(int(d.get("downloaded_bytes", 0) * 100 / total))
        elif status == "finished":
            done.append(d.get("filename"))

    opts = {
        "outtmpl": os.path.join(out_dir, "%(extractor)s_%(id)s.%(ext)s"),
        # No ffmpeg on the phone, so ask for a single pre-merged file.
        "format": "best[ext=mp4]/best",
        "noplaylist": True,
        "quiet": True,
        "no_warnings": True,
        "noprogress": True,
        "progress_hooks": [hook],
        "socket_timeout": 20,
        "retries": 2,
    }
    if cookies and os.path.exists(cookies):
        opts["cookiefile"] = cookies
    with yt_dlp.YoutubeDL(opts) as ydl:
        ydl.download([url])
    return [f for f in done if f and os.path.exists(f)]


def _run_gallerydl(url, out_dir, cookies, cb):
    import logging
    from gallery_dl import config, job

    class Catch(logging.Handler):
        def __init__(self):
            super().__init__(level=logging.ERROR)
            self.msgs = []

        def emit(self, record):
            try:
                self.msgs.append(self.format(record))
            except Exception:
                pass

    catch = Catch()
    root = logging.getLogger()
    root.addHandler(catch)
    try:
        config.clear()
        config.set((), "base-directory", out_dir)
        config.set(("extractor",), "directory", [])  # flat, no sub-folders
        if cookies and os.path.exists(cookies):
            config.set(("extractor",), "cookies", cookies)
        before = set(os.listdir(out_dir))
        status = job.DownloadJob(url).run()
        files = _new_files(out_dir, before)
        if not files:
            detail = catch.msgs[-1] if catch.msgs else "exit status %s" % status
            raise RuntimeError(detail)
        return files
    finally:
        root.removeHandler(catch)


def _run_cobalt(url, out_dir, instance, cb):
    if not instance:
        raise RuntimeError("no cobalt instance set")
    body = json.dumps({"url": url}).encode("utf-8")
    req = urllib.request.Request(
        instance.rstrip("/") + "/",
        data=body,
        headers={
            "Accept": "application/json",
            "Content-Type": "application/json",
            "User-Agent": UA,
        },
    )
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            data = json.loads(r.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        raise RuntimeError("cobalt HTTP %s" % e.code)

    status = data.get("status")
    stamp = int(time.time())
    files = []
    if status in ("tunnel", "redirect"):
        name = _safe_name(data.get("filename") or "cobalt_%d" % stamp)
        files.append(_fetch(data["url"], os.path.join(out_dir, name), cb))
    elif status == "picker":
        for i, item in enumerate(data.get("picker", [])):
            ext = ".jpg" if item.get("type") == "photo" else ".mp4"
            path = os.path.join(out_dir, "cobalt_%d_%d%s" % (stamp, i, ext))
            files.append(_fetch(item["url"], path, cb))
    else:
        err = data.get("error")
        code = err.get("code") if isinstance(err, dict) else err
        raise RuntimeError(str(code or "cobalt returned " + str(status)))
    return files


def download(url, out_dir, order_json, cookies, cobalt_url, cb):
    """Try each engine in order; stop at the first one that produces files."""
    os.makedirs(out_dir, exist_ok=True)
    order = json.loads(order_json)
    errors = []
    for name in order:
        cb.engine(name, "trying")
        cb.log("Trying " + name + "...")
        before = set(os.listdir(out_dir))
        try:
            if name == "yt-dlp":
                files = _run_ytdlp(url, out_dir, cookies, cb)
            elif name == "gallery-dl":
                files = _run_gallerydl(url, out_dir, cookies, cb)
            elif name == "cobalt":
                files = _run_cobalt(url, out_dir, cobalt_url, cb)
            else:
                continue
            files = files or _new_files(out_dir, before)
            if not files:
                raise RuntimeError("no files produced")
            cb.engine(name, "done")
            cb.log(name + " worked")
            return json.dumps({"ok": True, "engine": name, "files": files})
        except Exception as e:
            reason = _msg(e)
            cb.engine(name, "failed")
            cb.log(name + " failed: " + reason)
            errors.append(name + ": " + reason)
            for f in _new_files(out_dir, before):  # drop partial leftovers
                try:
                    os.remove(f)
                except OSError:
                    pass
    return json.dumps({"ok": False, "errors": errors})
