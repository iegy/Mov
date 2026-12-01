"""Package staged model files into flat GitHub-Release assets plus manifest.json.
usage: make_release.py <stage_dir> <release_dir> <base_url>"""
import hashlib, json, os, shutil, sys

LIMIT = 2 * 1024**3  # GitHub release asset limit; stay strictly under


def _sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def make_release(stage_dir, release_dir, base_url, max_bytes=LIMIT):
    os.makedirs(release_dir, exist_ok=True)
    files = []
    for root, _, names in os.walk(stage_dir):
        for n in sorted(names):
            src = os.path.join(root, n)
            rel = os.path.relpath(src, stage_dir).replace(os.sep, "__")
            size = os.path.getsize(src)
            if size >= max_bytes:
                raise ValueError(f"{rel} is {size} bytes, over the release asset limit")
            dst = os.path.join(release_dir, rel)
            shutil.copyfile(src, dst)
            files.append({"name": rel, "size": size, "sha256": _sha256(dst), "url": f"{base_url.rstrip('/')}/{rel}"})
    files.sort(key=lambda f: f["name"])
    with open(os.path.join(release_dir, "manifest.json"), "w", encoding="utf-8") as f:
        json.dump({"version": 1, "files": files}, f, indent=1)
    return files


if __name__ == "__main__":
    make_release(sys.argv[1], sys.argv[2], sys.argv[3])
