"""Bob's Bunny: Carrot City — Hardened Cross-OS Save & Swag Backend (Mixed with MacBook PR #6 Save Hardening)."""
from __future__ import annotations

import hashlib
import json
import math
import os
import struct
import tempfile
import threading
import time
import uuid
from contextlib import contextmanager
from functools import wraps
from pathlib import Path
from flask import Flask, jsonify, request, send_from_directory
import platform_exclusive

VALID_SLOTS = {"headgear", "hoodie", "kicks", "trail"}
VALID_HEROES = {"bobs_bunny", "brick_badger", "roxy_sparks", "golden_bobs"}
HERO_ALIASES = {
    "bobs": "bobs_bunny",
    "brick": "brick_badger",
    "roxy": "roxy_sparks",
    "golden24k": "golden_bobs",
}
VALID_DRONE_MODES = {"attack", "scout", "guard"}
VALID_RANKS = {"S", "A", "B", "C"}
RANK_ORDER = {"S": 4, "A": 3, "B": 2, "C": 1}
ALLOWED_STAGE_IDS = set(range(1, 13))  # Stages 1..6 (World 1) + Stages 7..12 (World 2)
MAX_STAGE_ID = 12

# File replacement alone is atomic, but a read-modify-write is not.
# Both threads and separate desktop processes may point at the same save path.
_SAVE_TRANSACTION_LOCK = threading.RLock()


@contextmanager
def cross_process_save_lock():
    """Serialize save transactions across processes sharing one data directory.

    The lock file is intentionally persistent: deleting it while a process holds
    it would allow a second process to lock a different inode. This is a local
    filesystem lock, not a network/distributed datastore transaction.
    """
    lock_path = _save_path().with_suffix(".lock")
    lock_path.parent.mkdir(parents=True, exist_ok=True)
    with lock_path.open("a+b") as handle:
        if os.name == "nt":
            import msvcrt
            # msvcrt locks an existing one-byte range from the current position.
            handle.seek(0, os.SEEK_END)
            if handle.tell() == 0:
                handle.write(b"\0")
                handle.flush()
            deadline = time.monotonic() + 15.0
            while True:
                try:
                    handle.seek(0)
                    msvcrt.locking(handle.fileno(), msvcrt.LK_NBLCK, 1)
                    break
                except OSError:
                    if time.monotonic() >= deadline:
                        raise TimeoutError("Timed out waiting for save profile file lock")
                    time.sleep(0.025)
            try:
                yield
            finally:
                handle.seek(0)
                msvcrt.locking(handle.fileno(), msvcrt.LK_UNLCK, 1)
        else:
            import fcntl
            fcntl.flock(handle.fileno(), fcntl.LOCK_EX)
            try:
                yield
            finally:
                fcntl.flock(handle.fileno(), fcntl.LOCK_UN)


def synchronized_save_transaction(function):
    @wraps(function)
    def wrapped(*args, **kwargs):
        with _SAVE_TRANSACTION_LOCK:
            with cross_process_save_lock():
                return function(*args, **kwargs)
    return wrapped

DEFAULT_SAVE = {
    "carrots": 0,
    "golden_shards": 0,
    "high_score": 0,
    "unlocked_stage": 1,
    "selected_hero": "bobs_bunny",
    "drone_mode": "attack",
    "stage_stars": {},
    "stage_ranks": {},
    "best_times_sec": {},
    "boss_rush_records": {},
    "owned_swag": ["aviator_goggles", "carrot_hoodie", "emerald_kicks", "amber_spark"],
    "equipped": {
        "headgear": "aviator_goggles",
        "hoodie": "carrot_hoodie",
        "kicks": "emerald_kicks",
        "trail": "amber_spark",
    },
    "fox_hunt_wins": 0,
    "ghost_beats": 0,
    "badges": ["Carrot City Rookie"],
}

SWAG_CATALOG = [
    {"id": "aviator_goggles", "slot": "headgear", "name": "Carrot City Aviator Goggles", "cost": 0, "color": "#FF9A2E"},
    {"id": "swag_shades", "slot": "headgear", "name": "24K Swag Shades", "cost": 80, "color": "#FACC15"},
    {"id": "crown_ears", "slot": "headgear", "name": "Golden World Crown", "cost": 250, "color": "#F59E0B"},
    {"id": "carrot_hoodie", "slot": "hoodie", "name": "Canonical Orange-White Jacket", "cost": 0, "color": "#FF6B2C"},
    {"id": "cyber_jacket", "slot": "hoodie", "name": "Toky-Oat Neon Jacket", "cost": 110, "color": "#38BDF8"},
    {"id": "gold_tux", "slot": "hoodie", "name": "24K Golden Drip", "cost": 300, "color": "#FBBF24"},
    {"id": "emerald_kicks", "slot": "kicks", "name": "White & Yellow Classic Kicks", "cost": 0, "color": "#FACC15"},
    {"id": "spring_kicks", "slot": "kicks", "name": "Spring-Loaded High-Tops", "cost": 95, "color": "#2EE58D"},
    {"id": "amber_spark", "slot": "trail", "name": "Carrot Amber Trail", "cost": 0, "color": "#FF9A2E"},
    {"id": "rainbow_rift", "slot": "trail", "name": "Golden Rift Rainbow Trail", "cost": 160, "color": "#A855F7"},
]
CATALOG_BY_ID = {item["id"]: item for item in SWAG_CATALOG}


def _save_path() -> Path:
    return platform_exclusive.local_data_dir("bobs-bunny-carrot-city") / "save_profile.json"


def _safe_nonneg_int(val, default: int = 0, cap: int = 9999999) -> int:
    try:
        f = float(val)
        if not math.isfinite(f):
            return default
        return max(0, min(cap, int(f)))
    except Exception:
        return default


def validate_boss_rush_record(raw: dict) -> dict:
    """Validate Boss Rush per-hero records (rank in S/A/B/C, best_ticks in 60..216000, full_swag bool)."""
    if not isinstance(raw, dict):
        return {}
    clean = {}
    for raw_hero, entry in raw.items():
        if not isinstance(entry, dict):
            continue
        hero_key = HERO_ALIASES.get(str(raw_hero), str(raw_hero))
        if hero_key not in VALID_HEROES:
            continue
        rank = str(entry.get("rank") or "").upper()
        best_ticks = entry.get("best_ticks")
        if (
            rank in VALID_RANKS
            and isinstance(best_ticks, int)
            and not isinstance(best_ticks, bool)
            and 60 <= best_ticks <= 216000
        ):
            clean[hero_key] = {
                "rank": rank,
                "best_ticks": best_ticks,
                "full_swag": bool(entry.get("full_swag", False)),
            }
    return clean


def build_boss_rush_leaderboard(records: dict) -> list[dict]:
    clean = validate_boss_rush_record(records)
    rows = [
        {
            "hero": hero,
            "rank": rec["rank"],
            "best_ticks": rec["best_ticks"],
            "time_sec": round(rec["best_ticks"] / 60.0, 2),
            "full_swag": bool(rec.get("full_swag", False)),
        }
        for hero, rec in clean.items()
    ]
    rows.sort(key=lambda r: (-RANK_ORDER.get(r["rank"], 0), r["best_ticks"], r["hero"]))
    return rows


@synchronized_save_transaction
def record_boss_rush_run(raw_payload: dict) -> tuple[bool, dict | str]:
    """Validate and atomically persist a Boss Rush completion record with NaN/bounds clamping."""
    if not isinstance(raw_payload, dict):
        return False, "Invalid boss rush payload"
    raw_hero = str(raw_payload.get("hero") or raw_payload.get("selected_hero") or "").strip()
    hero_key = HERO_ALIASES.get(raw_hero, raw_hero)
    if hero_key not in VALID_HEROES:
        return False, f"Invalid hero: {raw_hero!r}"
    rank = str(raw_payload.get("rank") or "").upper()
    if rank not in VALID_RANKS:
        return False, f"Invalid rank: {rank!r}"
    raw_ticks = raw_payload.get("best_ticks", raw_payload.get("ticks"))
    if isinstance(raw_ticks, bool) or not isinstance(raw_ticks, (int, float)) or not math.isfinite(float(raw_ticks)):
        return False, "Invalid best_ticks value"
    ticks = int(raw_ticks)
    if ticks < 60 or ticks > 216000:
        return False, "best_ticks must be within 60..216000 (1s..60m at 60Hz)"
    full_swag = bool(raw_payload.get("full_swag", False))

    cur = load_save()
    existing = (cur.get("boss_rush_records") or {}).get(hero_key)
    improved = (
        not existing
        or RANK_ORDER.get(rank, 0) > RANK_ORDER.get(existing.get("rank", ""), 0)
        or (rank == existing.get("rank") and ticks < int(existing.get("best_ticks", 216001)))
    )
    if improved:
        cur.setdefault("boss_rush_records", {})[hero_key] = {
            "rank": rank,
            "best_ticks": ticks,
            "full_swag": full_swag,
        }
    saved = write_save(cur)
    return True, {
        "ok": True,
        "improved": improved,
        "record": saved["boss_rush_records"][hero_key],
        "leaderboard": build_boss_rush_leaderboard(saved["boss_rush_records"]),
        "save": saved,
    }


def sanitize_save(raw: dict) -> dict:
    """PR #6 + v1.2.0 hardening: clamp negative/NaN stats, validate Stages 1..12, heroes, drone mode, ranks, Boss Rush, and shop slots."""
    out = dict(DEFAULT_SAVE)
    out["equipped"] = dict(DEFAULT_SAVE["equipped"])
    out["owned_swag"] = list(DEFAULT_SAVE["owned_swag"])
    out["stage_stars"] = {}
    out["stage_ranks"] = {}
    out["best_times_sec"] = {}
    out["boss_rush_records"] = {}
    out["badges"] = list(DEFAULT_SAVE["badges"])
    if not isinstance(raw, dict):
        return out

    out["carrots"] = _safe_nonneg_int(raw.get("carrots", 0), 0)
    out["golden_shards"] = _safe_nonneg_int(raw.get("golden_shards", 0), 0, cap=10)
    out["high_score"] = _safe_nonneg_int(raw.get("high_score", 0), 0)
    out["unlocked_stage"] = max(1, min(MAX_STAGE_ID, _safe_nonneg_int(raw.get("unlocked_stage", 1), 1, cap=MAX_STAGE_ID)))
    out["fox_hunt_wins"] = _safe_nonneg_int(raw.get("fox_hunt_wins", 0), 0)
    out["ghost_beats"] = _safe_nonneg_int(raw.get("ghost_beats", 0), 0)
    raw_hero = str(raw.get("selected_hero") or "bobs_bunny")
    hero = HERO_ALIASES.get(raw_hero, raw_hero)
    out["selected_hero"] = hero if hero in VALID_HEROES else "bobs_bunny"
    dmode = str(raw.get("drone_mode") or "attack").lower()
    out["drone_mode"] = dmode if dmode in VALID_DRONE_MODES else "attack"

    if isinstance(raw.get("owned_swag"), list):
        valid_owned = {x for x in raw["owned_swag"] if isinstance(x, str) and x in CATALOG_BY_ID}
        valid_owned.update(DEFAULT_SAVE["owned_swag"])
        out["owned_swag"] = sorted(valid_owned)

    if isinstance(raw.get("equipped"), dict):
        for slot, item_id in raw["equipped"].items():
            if slot in VALID_SLOTS and item_id in CATALOG_BY_ID and CATALOG_BY_ID[item_id]["slot"] == slot and item_id in out["owned_swag"]:
                out["equipped"][slot] = item_id

    if isinstance(raw.get("stage_stars"), dict):
        for k, v in raw["stage_stars"].items():
            sid = _safe_nonneg_int(k, 0, cap=999)
            if sid in ALLOWED_STAGE_IDS:
                out["stage_stars"][str(sid)] = max(0, min(3, _safe_nonneg_int(v, 0, cap=3)))

    if isinstance(raw.get("stage_ranks"), dict):
        for k, v in raw["stage_ranks"].items():
            sid = _safe_nonneg_int(k, 0, cap=999)
            rv = str(v or "").upper()
            if sid in ALLOWED_STAGE_IDS and rv in VALID_RANKS:
                out["stage_ranks"][str(sid)] = rv

    if isinstance(raw.get("best_times_sec"), dict):
        for k, v in raw["best_times_sec"].items():
            sid = _safe_nonneg_int(k, 0, cap=999)
            try:
                tf = float(v)
            except Exception:
                continue
            if sid in ALLOWED_STAGE_IDS and math.isfinite(tf) and 0.1 <= tf <= 3600.0:
                out["best_times_sec"][str(sid)] = round(tf, 2)

    out["boss_rush_records"] = validate_boss_rush_record(raw.get("boss_rush_records"))

    if isinstance(raw.get("badges"), list):
        out["badges"] = [str(b)[:48] for b in raw["badges"][:24] if str(b).strip()]
    return out


class SaveCorruptionError(ValueError):
    """An existing save cannot be trusted; never replace it with defaults."""


def load_save() -> dict:
    p = _save_path()
    try:
        serialized = p.read_text(encoding="utf-8")
    except FileNotFoundError:
        return sanitize_save(DEFAULT_SAVE)
    except (OSError, UnicodeError) as exc:
        raise SaveCorruptionError("Existing save profile is unreadable") from exc
    try:
        raw = json.loads(serialized)
    except (ValueError, UnicodeError) as exc:
        raise SaveCorruptionError("Existing save profile is malformed") from exc
    if not isinstance(raw, dict):
        raise SaveCorruptionError("Existing save profile must be a JSON object")
    return sanitize_save(raw)


class SaveDurabilityUncertainError(OSError):
    """Replacement occurred, but directory durability was not confirmed."""


def export_corrupt_save_evidence() -> dict:
    """Copy a corrupt save byte-for-byte without modifying or repairing it."""
    source = _save_path()
    if not source.exists() or not source.is_file():
        raise FileNotFoundError("Save profile does not exist")

    try:
        load_save()
    except SaveCorruptionError:
        pass
    else:
        raise ValueError("Existing save profile is valid; corrupt-save export refused")

    original = source.read_bytes()
    digest = hashlib.sha256(original).hexdigest()
    export_dir = source.parent / "recovery_exports"
    export_dir.mkdir(parents=True, exist_ok=True)
    if os.name == "posix":
        os.chmod(export_dir, 0o700)

    target = export_dir / f"save_profile.corrupt.{uuid.uuid4().hex}.bin"
    with target.open("xb") as handle:
        handle.write(original)
        handle.flush()
        os.fsync(handle.fileno())
    if os.name == "posix":
        os.chmod(target, 0o600)

    copied = target.read_bytes()
    if copied != original:
        target.unlink(missing_ok=True)
        raise OSError("Corrupt-save evidence verification failed: byte mismatch")
    copied_digest = hashlib.sha256(copied).hexdigest()
    if copied_digest != digest:
        target.unlink(missing_ok=True)
        raise OSError("Corrupt-save evidence verification failed: SHA-256 mismatch")

    try:
        _sync_save_directory(export_dir)
    except OSError as exc:
        raise SaveDurabilityUncertainError(
            "Corrupt-save evidence was copied, but export-directory durability could not be confirmed"
        ) from exc

    return {
        "ok": True,
        "export_path": str(target),
        "sha256": digest,
        "bytes": len(original),
        "original_preserved": source.read_bytes() == original,
        "repaired": False,
    }

def _sync_save_directory(directory: Path) -> None:
    # POSIX directory fsync persists the rename on supported filesystems.
    # Windows retains atomic replacement; directory durability is not certified.
    if os.name != "posix":
        return
    fd = os.open(directory, os.O_RDONLY | getattr(os, "O_DIRECTORY", 0))
    try:
        os.fsync(fd)
    finally:
        os.close(fd)


def write_save(data: dict) -> dict:
    clean = sanitize_save(data)
    p = _save_path()
    p.parent.mkdir(parents=True, exist_ok=True)
    # Atomic replacement avoids exposing partially written JSON.
    fd, tmp_name = tempfile.mkstemp(prefix="bunny_save_", suffix=".tmp", dir=str(p.parent))
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as f:
            json.dump(clean, f, indent=2)
            # Ensure the new JSON reaches the filesystem before exposing it.
            f.flush()
            os.fsync(f.fileno())
        os.replace(tmp_name, p)
    except Exception:
        Path(tmp_name).unlink(missing_ok=True)
        raise
    try:
        _sync_save_directory(p.parent)
    except OSError as exc:
        # The rename already happened; do not suggest rollback or blindly retry.
        raise SaveDurabilityUncertainError("Save replaced; directory sync failed") from exc
    return clean


def _resolve_models_dir(bundle_root: Path) -> Path:
    candidates = [
        bundle_root / "models",
        bundle_root.parent / "assets" / "models",
        Path(__file__).resolve().parents[1] / "assets" / "models",
    ]
    for cand in candidates:
        if cand.is_dir():
            return cand
    return candidates[2]


def _inspect_glb_summary(glb_path: Path) -> dict:
    raw = glb_path.read_bytes()
    magic, version, _, json_len, chunk_type = struct.unpack("<4sIIII", raw[:20])
    if magic != b"glTF" or version != 2 or chunk_type != 0x4E4F534A:
        raise ValueError(f"Invalid GLB header in {glb_path.name}")
    gltf = json.loads(raw[20 : 20 + json_len].rstrip(b" \x00").decode("utf-8"))
    accessors = gltf.get("accessors") or []
    verts = 0
    tris = 0
    for m in gltf.get("meshes") or []:
        for p in m.get("primitives") or []:
            pa = (p.get("attributes") or {}).get("POSITION")
            ia = p.get("indices")
            if pa is not None and pa < len(accessors):
                verts += int(accessors[pa].get("count", 0))
            if ia is not None and ia < len(accessors):
                tris += int(accessors[ia].get("count", 0)) // 3
    skins = gltf.get("skins") or []
    joints = sum(len(s.get("joints") or []) for s in skins)
    anims = [a.get("name", "") for a in (gltf.get("animations") or [])]
    meshes = gltf.get("meshes") or []
    morphs = list(((meshes[0].get("extras") or {}).get("targetNames") or [])) if meshes else []
    sockets = [n.get("name", "") for n in (gltf.get("nodes") or []) if str(n.get("name", "")).startswith("socket_")]
    return {
        "verts": verts,
        "tris": tris,
        "joints": joints,
        "clips": anims,
        "morphs": morphs,
        "sockets": sockets,
        "materials": len(gltf.get("materials") or []),
        "size_kb": len(raw) // 1024,
    }


def start_server(port: int, bundle_root: Path, meta: dict):
    app = Flask(__name__)
    ui_dir = bundle_root / "ui"
    assets_dir = bundle_root / "assets"
    models_dir = _resolve_models_dir(bundle_root)
    canonical_local_origin = f"http://127.0.0.1:{port}"
    canonical_host = f"127.0.0.1:{port}"

    @app.before_request
    def guard_browser_origin_on_local_api():
        # A localhost binding does NOT make browser writes same-origin:
        # an unrelated web page can send a simple text/plain no-cors POST.
        # Only the locally served app's exact origin may write through a
        # browser. A missing Origin is retained for native/non-browser
        # callers and does not constitute authentication of local processes.
        if not request.path.startswith("/api/"):
            return None
        if request.host != canonical_host:
            return jsonify({
                "ok": False, "code": "INVALID_LOCAL_HOST",
                "error": "API requests must use the app's exact local host.",
            }), 403
        if request.method not in {"POST", "PUT", "PATCH", "DELETE"}:
            return None
        origin = request.headers.get("Origin")
        if origin is not None and origin != canonical_local_origin:
            return jsonify({
                "ok": False, "code": "CROSS_ORIGIN_WRITE_BLOCKED",
                "error": "Cross-origin writes to the local game profile are forbidden.",
            }), 403
        site = request.headers.get("Sec-Fetch-Site")
        if site is not None and site not in {"same-origin", "none"}:
            return jsonify({
                "ok": False, "code": "CROSS_ORIGIN_WRITE_BLOCKED",
                "error": "Browser write must originate from the local game interface.",
            }), 403
        # A simple cross-origin form/no-cors POST must not use get_json(force=True)
        # to bypass the application/json preflight protection.
        if request.path in {"/api/save", "/api/swag/buy", "/api/boss-rush/save"} and not request.is_json:
            return jsonify({
                "ok": False, "code": "JSON_CONTENT_TYPE_REQUIRED",
                "error": "This game API accepts only application/json write payloads.",
            }), 415
        return None

    @app.errorhandler(SaveCorruptionError)
    def corrupt_profile(_error):
        # Do not silently reset the profile or return a successful default save.
        return jsonify({
            "ok": False,
            "code": "SAVE_PROFILE_CORRUPT",
            "error": "The saved profile could not be read. Original data was preserved.",
        }), 409

    @app.errorhandler(SaveDurabilityUncertainError)
    def uncertain_save(_error):
        return jsonify({
            "ok": False,
            "code": "SAVE_DURABILITY_UNCERTAIN",
            "error": "Save replacement occurred, but durability could not be confirmed. Reload the profile before retrying.",
        }), 503

    @app.route("/")
    def index():
        return send_from_directory(ui_dir, "index.html")

    @app.route("/assets/<path:filename>")
    def serve_assets(filename):
        return send_from_directory(assets_dir, filename)

    @app.route("/models/<path:filename>")
    def serve_models(filename):
        return send_from_directory(models_dir, filename, mimetype="model/gltf-binary")

    @app.route("/api/models/manifest")
    def models_manifest():
        entries = []
        for category in ("characters", "villains", "worlds"):
            sub = models_dir / category
            if not sub.is_dir():
                continue
            for p in sorted(sub.glob("*.glb")):
                try:
                    info = _inspect_glb_summary(p)
                    info["id"] = p.stem
                    info["category"] = category
                    info["url"] = f"/models/{category}/{p.name}"
                    entries.append(info)
                except Exception as exc:
                    entries.append({"id": p.stem, "category": category, "url": f"/models/{category}/{p.name}", "error": str(exc)})
        return jsonify({"ok": True, "count": len(entries), "models": entries})

    @app.route("/api/health")
    def health():
        return jsonify({"ok": True, "app": meta["title"], "version": meta["version"], "edition": "MacBook PR#1/#2/#6 + Windows Unified"})

    @app.route("/api/meta")
    def get_meta():
        return jsonify(meta)

    @app.route("/api/platform")
    def get_platform():
        return jsonify(platform_exclusive.get_system_overview())

    @app.route("/api/save/export-corrupt", methods=["POST"])
    @synchronized_save_transaction
    def export_corrupt_save_route():
        try:
            result = export_corrupt_save_evidence()
        except FileNotFoundError:
            return jsonify({
                "ok": False,
                "code": "SAVE_PROFILE_MISSING",
                "error": "No save profile exists to export.",
            }), 404
        except ValueError:
            return jsonify({
                "ok": False,
                "code": "SAVE_PROFILE_NOT_CORRUPT",
                "error": "The current save profile is valid; corrupt-save evidence export was refused.",
            }), 409
        return jsonify(result)

    @app.route("/api/save", methods=["GET", "POST"])
    @synchronized_save_transaction
    def save_route():
        if request.method == "GET":
            return jsonify({"save": load_save(), "catalog": SWAG_CATALOG})
        body = request.get_json(force=True, silent=True)
        if not isinstance(body, dict):
            return jsonify({"ok": False, "error": "Invalid save payload"}), 400
        cur = load_save()
        cur.update(body)
        saved = write_save(cur)
        return jsonify({"ok": True, "save": saved})

    @app.route("/api/swag/buy", methods=["POST"])
    @synchronized_save_transaction
    def buy_swag():
        body = request.get_json(force=True, silent=True) or {}
        item_id = body.get("id")
        item = CATALOG_BY_ID.get(item_id)
        if not item or item["slot"] not in VALID_SLOTS:
            return jsonify({"ok": False, "error": "Unknown or invalid swag item"}), 404
        cur = load_save()
        if item_id not in cur["owned_swag"]:
            if cur["carrots"] < item["cost"]:
                return jsonify({"ok": False, "error": f"Need {item['cost']} carrots (have {cur['carrots']})"}), 400
            cur["carrots"] -= item["cost"]
            cur["owned_swag"].append(item_id)
        cur["equipped"][item["slot"]] = item_id
        saved = write_save(cur)
        return jsonify({"ok": True, "save": saved})

    @app.route("/api/boss-rush/save", methods=["POST"])
    def save_boss_rush():
        body = request.get_json(force=True, silent=True)
        ok, payload = record_boss_rush_run(body)
        if not ok:
            return jsonify({"ok": False, "error": payload}), 400
        return jsonify(payload)

    @app.route("/api/boss-rush/leaderboard", methods=["GET"])
    def get_boss_rush_leaderboard():
        cur = load_save()
        return jsonify({
            "ok": True,
            "leaderboard": build_boss_rush_leaderboard(cur.get("boss_rush_records") or {}),
        })

    @app.route("/api/<path:unknown>", methods=["GET", "POST", "PUT", "DELETE"])
    def api_not_found(unknown):
        return jsonify({"ok": False, "error": f"Unknown API endpoint: /api/{unknown}"}), 404

    app.run(host="127.0.0.1", port=port, debug=False, use_reloader=False, threaded=True)
