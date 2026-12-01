import hashlib, json, os, sys
sys.path.insert(0, os.path.dirname(__file__))
import make_release as mr


def _stage(tmp_path, files):
    for name, data in files.items():
        p = tmp_path / "stage" / name
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_bytes(data)
    return tmp_path / "stage", tmp_path / "rel"


def test_manifest_matches_files(tmp_path):
    stage, rel = _stage(tmp_path, {"a.bin": b"hello", "sub/b.bin": b"world!!"})
    mr.make_release(str(stage), str(rel), "https://example.com/dl")
    m = json.loads((rel / "manifest.json").read_text())
    assert m["version"] == 1
    by = {f["name"]: f for f in m["files"]}
    assert set(by) == {"a.bin", "sub__b.bin"}  # release assets are flat: '/' -> '__'
    for f in m["files"]:
        data = (rel / f["name"]).read_bytes()
        assert f["size"] == len(data) and f["sha256"] == hashlib.sha256(data).hexdigest()
        assert f["url"] == "https://example.com/dl/" + f["name"]


def test_each_file_under_2gb(tmp_path):
    stage, rel = _stage(tmp_path, {"a.bin": b"x"})
    mr.make_release(str(stage), str(rel), "u")
    assert all(f["size"] < 2 * 1024**3 for f in json.loads((rel / "manifest.json").read_text())["files"])


def test_rejects_file_over_limit(tmp_path):
    import pytest
    stage, rel = _stage(tmp_path, {"a.bin": b"x"})
    with pytest.raises(ValueError):
        mr.make_release(str(stage), str(rel), "u", max_bytes=0)
