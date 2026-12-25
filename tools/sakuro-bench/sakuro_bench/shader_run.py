"""On-device shader benchmark: quality and GPU cost of user-shader chains.

Drives ShaderBenchTest (engine-media3 androidTest) on one or more adb devices.
The chains run through the same user-shader runtime the app ships, without a
decoder, display or player, so the numbers describe the shader graph alone.

Stages, each resumable from the output folder:
  corpus  — reference frames and degraded inputs from a high-resolution master;
  render  — every chain upscales every input, metrics are computed on the host;
  throughput — frames submitted back to back, the cost of a chain;
  paced   — one frame per video period, whether a chain fits playback.
"""
from __future__ import annotations

import hashlib
import json
import re
import shutil
import statistics
import subprocess
import tempfile
import threading
import time
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import numpy as np
from PIL import Image

from . import fr

TOOL = Path(__file__).resolve().parent.parent
REPO = TOOL.parent.parent
CACHE = TOOL / ".cache" / "shaders"
CASES = TOOL / "shaders" / "cases.json"
APK = REPO / "engine/engine-media3/build/outputs/apk/androidTest/debug/engine-media3-debug-androidTest.apk"
PACKAGE = "com.rinwave.sakuro.engine.media3.test"
TEST_CLASS = "com.rinwave.sakuro.engine.media3.ShaderBenchTest"
# The app cannot write into folders adb creates, so inputs and results live apart.
REMOTE_IN = "/data/local/tmp/sakuro-shader-bench"
REMOTE_OUT = f"/sdcard/Android/data/{PACKAGE}/files/bench"

TARGET = (1920, 1080)
FPS = 24000 / 1001
CLIP_FRAMES = 25
PICKED_FRAME = 12  # mid-GOP, so the compressed input carries inter-frame artefacts
# name -> (input height, x264 CRF or None for a clean downscale)
CONDITIONS = {"540-clean": (540, None), "540-crf27": (540, 27), "720-crf27": (720, 27)}
METRICS = ("vmaf_neg", "vmaf", "ssim", "psnr_y")
BOOTSTRAP = 10_000
COOL_DOWN_S = 120
MODERATE = 2  # Android: LIGHT (1) does not affect the user experience, MODERATE throttles
SCORING = threading.Lock()  # ffmpeg already fills the host for one device


class BenchError(RuntimeError):
    pass


def _run(*command: object, **kwargs) -> subprocess.CompletedProcess:
    proc = subprocess.run([str(c) for c in command], capture_output=True, text=True, **kwargs)
    if proc.returncode:
        raise BenchError(f"{command[0]} failed: {(proc.stderr or proc.stdout).strip()[-600:]}")
    return proc


def _ffmpeg(*arguments: object) -> None:
    _run("ffmpeg", "-hide_banner", "-loglevel", "error", "-y", *arguments)


# --- Shaders -----------------------------------------------------------------

def _source(spec: dict) -> str:
    if "path" in spec:
        text = (REPO / spec["path"]).read_text()
    else:
        cached = CACHE / f"{spec['sha256']}.glsl"
        if not cached.exists():
            CACHE.mkdir(parents=True, exist_ok=True)
            with urllib.request.urlopen(spec["url"], timeout=30) as response:
                data = response.read()
            if hashlib.sha256(data).hexdigest() != spec["sha256"]:
                raise BenchError(f"checksum mismatch for {spec['url']}")
            cached.write_bytes(data)
        text = cached.read_text()
    for old, new in spec.get("replace", ()):
        if old not in text:
            raise BenchError(f"replacement not found: {old!r}")
        text = text.replace(old, new)
    return text


def to_mediump(text: str) -> str:
    """Half precision for arithmetic; every vec2 stays highp because FP16 cannot address a 1080p texture.

    Inserted per pass, after the directives and any #extension lines, which GLSL
    requires first. Explicit FP16 types, where a driver has them, are unaffected.
    Depth-to-space passes stay highp: Adreno 730 fails to link them in mediump,
    and a single texture read per pixel has nothing to gain.
    """
    lines, out, pending, skip, previous_directive = text.split("\n"), [], False, False, False
    for line in lines:
        directive = line.startswith("//!")
        if directive and re.match(r"//!(HOOK|DESC)\b", line):
            if not previous_directive:
                skip = False
            skip = skip or "depth-to-space" in line.lower()
            pending = True
        elif directive and re.match(r"//!(PARAM|TEXTURE|BUFFER)\b", line):
            pending = False
        if pending and not directive and line.strip() and not line.startswith("#extension"):
            if not skip:
                out.append("precision mediump float;")
            pending = False
        out.append(line if directive else re.sub(r"(?<!highp )\bvec2 (?=\w)", "highp vec2 ", line))
        previous_directive = directive
    return "\n".join(out)


def to_direct_fetch(text: str) -> str:
    """Experiment: ArtCNN and CuNNy convolutions read the texture instead of a workgroup copy of it.

    Both copy each layer into `shared` memory first. Mali backs that memory with
    system RAM, so the copy may cost more than it saves. The arithmetic is unchanged.
    """
    out = []
    for block in re.split(r"(?m)(?=^//!DESC )", text):
        if not re.search(r"(?m)^shared ", block):
            out.append(block)
            continue
        if "const ivec2 input_base" in block:  # ArtCNN
            scale = re.search(r"const ivec2 input_base = .*\* (ivec2\(\d+, \d+\));", block).group(1)
            reads = dict(re.findall(r"inp\[(\d+)\]\[y\]\[x\] = (.*);", block))
            block = re.sub(r"(?ms)^    for \(uint y.*?^    barrier\(\);\n", "", block)
            block = re.sub(r"(?m)^    (const uvec2 local_xy|ivec2 base) = .*\n", "", block)

            def fetch(match: re.Match) -> str:
                layer, y, x = match.groups()
                at = f"(ivec2(gl_GlobalInvocationID) + ivec2({x}, {y}) - offset) * {scale}"
                return reads[layer].replace("input_base", at)

            block = re.sub(r"(?m)^    const ", "    ", block)  # GLSL ES wants constant expressions there
            block = re.sub(r"inp\[(\d+)\]\[local_xy\.y \+ (\d+)\]\[local_xy\.x \+ (\d+)\]", fetch, block)
        else:  # CuNNy
            reads = dict(re.findall(r"G\[(\d+)\]\[ay\]\[ax\] = (l\d+)\(x - 1, y - 1\);", block))
            block = re.sub(r"(?ms)^\tfor \(int y.*?^\tbarrier\(\);\n", "", block)
            block = re.sub(r"G\[(\d+)\]\[xy\.y ?\+ ?(\d+)\]\[xy\.x ?\+ ?(\d+)\]",
                           lambda m: f"{reads[m[1]]}({int(m[3]) - 1}, {int(m[2]) - 1})", block)
        block = re.sub(r"(?m)^shared .*\n", "", block)
        if re.search(r"\binp\[|\bG\[", block):
            raise BenchError("unrecognised convolution layout")
        out.append(block)
    return "".join(out)


def _write_shaders(config: dict, folder: Path) -> list[dict]:
    folder.mkdir(parents=True, exist_ok=True)
    cases = []
    for case in config["cases"]:
        files = []
        for name in case["sources"]:
            text = _source(config["sources"][name])
            if case.get("directFetch"):
                text = to_direct_fetch(text)
                name += "-fetch"
            if case.get("mediump"):
                text = to_mediump(text)
                name += "-fp16"
            (folder / f"{name}.glsl").write_text(text)
            files.append(f"{name}.glsl")
        cases.append({"name": case["name"], "files": files})
    return cases


# --- Corpus ------------------------------------------------------------------

def build_corpus(master: Path, count: int, out: Path) -> list[str]:
    """[count] frames spread evenly over the middle 90 % of the master; flat frames are replaced."""
    done = out / "corpus.json"
    if done.exists():
        saved = json.loads(done.read_text())
        if saved["master"] != str(master) or len(saved["frames"]) != count:
            raise BenchError(f"{out} holds another corpus; choose a new --out")
        return [f["id"] for f in saved["frames"]]
    duration = float(_run("ffprobe", "-v", "error", "-show_entries", "format=duration",
                          "-of", "csv=p=0", master).stdout)
    for name in ("master", "inputs", "clips"):
        (out / name).mkdir(parents=True, exist_ok=True)
    slot = duration * 0.9 / count

    def pick(index: int) -> dict:
        for attempt in (0.5, 0.25, 0.75, 0.1, 0.9):
            start = duration * 0.05 + slot * (index + attempt)
            clip = out / "clips" / f"{index:02d}.mkv"
            _ffmpeg("-ss", f"{start:.3f}", "-i", master, "-frames:v", CLIP_FRAMES, "-an", "-sn",
                    "-vf", f"scale={TARGET[0]}:{TARGET[1]}:flags=lanczos,format=yuv420p", "-c:v", "ffv1", clip)
            reference = out / "master" / f"f{index:02d}.png"
            _still(clip, reference)
            luma = np.asarray(Image.open(reference).convert("L"), dtype=np.float32)
            # Fades and title cards score near-perfectly with any scaler and only dilute the mean.
            if float(np.abs(np.diff(luma, axis=1)).mean()) >= 0.8:
                return {"id": f"f{index:02d}", "start": round(start, 3)}
        raise BenchError(f"no detailed frame near {start:.0f} s")

    def degrade(frame: dict) -> None:
        clip = out / "clips" / f"{int(frame['id'][1:]):02d}.mkv"
        for name, (height, crf) in CONDITIONS.items():
            width = height * TARGET[0] // TARGET[1]
            small = out / "clips" / f"{frame['id']}-{name}.mkv"
            codec = ["-c:v", "ffv1"] if crf is None else ["-c:v", "libx264", "-preset", "medium", "-crf", crf]
            _ffmpeg("-i", clip, "-vf", f"scale={width}:{height}:flags=lanczos+accurate_rnd", *codec, small)
            _still(small, out / "inputs" / f"{name}__{frame['id']}.png")

    with ThreadPoolExecutor(4) as pool:
        frames = list(pool.map(pick, range(count)))
        list(pool.map(degrade, frames))
    shutil.rmtree(out / "clips")
    done.write_text(json.dumps({"master": str(master), "frames": frames}, indent=2))
    return [f["id"] for f in frames]


def _still(clip: Path, png: Path) -> None:
    _ffmpeg("-i", clip, "-vf", f"select=eq(n\\,{PICKED_FRAME}),"
            "scale=in_color_matrix=bt709:in_range=tv:flags=bicubic+accurate_rnd+full_chroma_int,format=rgb24",
            "-frames:v", 1, png)


# --- Device ------------------------------------------------------------------

class Device:
    def __init__(self, serial: str, out: Path):
        self.serial = serial
        self.model = self.shell("getprop ro.product.model").strip()
        self.out = out / re.sub(r"\W+", "-", self.model).strip("-").lower()
        self.out.mkdir(parents=True, exist_ok=True)

    def adb(self, *arguments: object, **kwargs) -> str:
        return _run("adb", "-s", self.serial, *arguments, **kwargs).stdout

    def shell(self, command: str) -> str:
        return self.adb("shell", command)

    def state(self) -> dict:
        battery = self.shell("dumpsys battery")
        thermal = re.search(r"Thermal Status: (\d+)", self.shell("dumpsys thermalservice"))
        value = lambda key: int(re.search(rf"^\s+{key}: (\d+)", battery, re.M).group(1))
        return {"batteryPercent": value("level"), "batteryC": value("temperature") / 10,
                "charging": "powered: true" in battery, "thermalStatus": int(thermal.group(1)) if thermal else None,
                "powerSave": self.shell("settings get global low_power").strip() == "1"}

    def cool_down(self) -> dict:
        """The state once the device reports no thermal pressure, or whatever it is after the time limit."""
        deadline = time.monotonic() + COOL_DOWN_S
        while (state := self.state())["thermalStatus"] and time.monotonic() < deadline:
            print(f"{self.model}: {state['batteryC']} °C, cooling down", flush=True)
            time.sleep(20)
        return state

    def instrument(self, method: str, arguments: str = "") -> None:
        output = self.shell(f"am instrument -w -e shaderBench true {arguments} -e class {TEST_CLASS}#{method} "
                            f"{PACKAGE}/androidx.test.runner.AndroidJUnitRunner")
        (self.out / f"{method}.log").write_text(output)
        if "OK (1 test)" not in output:
            raise BenchError(f"{self.model}: {method} failed\n{output[-1500:]}")

    def prepare(self, corpus: Path, cases: list[dict], shaders: Path, plan: dict) -> None:
        self.adb("install", "-r", "-t", APK)
        self.shell(f"rm -rf {REMOTE_IN}; mkdir -p {REMOTE_IN}")
        (self.out / "plan.json").write_text(json.dumps({**plan, "cases": cases}))
        self.adb("push", self.out / "plan.json", f"{REMOTE_IN}/plan.json")
        self.adb("push", shaders, f"{REMOTE_IN}/shaders")
        self.adb("push", corpus / "inputs", f"{REMOTE_IN}/frames")
        self.shell(f"chmod -R a+rX {REMOTE_IN}")

    def clock_log(self) -> "ClockLog":
        return ClockLog(self)

    def finish(self) -> None:
        self.adb("uninstall", PACKAGE)  # takes the results folder with it
        self.shell(f"rm -rf {REMOTE_IN}")


def connected() -> list[str]:
    """Every attached device once, even when it is reachable over both USB and Wi-Fi.

    Emulators are left out, because their GPU is the computer's; `--device` still accepts one.
    """
    serials = [line.split()[0] for line in _run("adb", "devices").stdout.splitlines()[1:]
               if line.endswith("\tdevice") and not line.startswith("emulator-")]
    unique: dict[str, str] = {}
    for serial in sorted(serials, key=lambda s: "._adb-tls" in s or ":" in s):  # USB first
        unique.setdefault(_run("adb", "-s", serial, "shell", "getprop ro.serialno").stdout.strip(), serial)
    return list(unique.values())


class ClockLog:
    """Samples the GPU clock next to a timing run; unavailable nodes simply leave the log empty."""

    NODES = ("/sys/class/misc/mali0/device/cur_freq", "/sys/class/kgsl/kgsl-3d0/gpuclk",
             "/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq")

    def __init__(self, device: Device):
        self.samples: list[tuple[int, float]] = []
        node = next((n for n in self.NODES if device.shell(f"cat {n} 2>/dev/null || true").strip().isdigit()), None)
        self.process = None
        if node:
            to_mhz = 1e3 if "mali" in node else 1e6
            loop = f"while true; do echo $(date +%s%3N) $(cat {node}); sleep 0.05; done"
            self.process = subprocess.Popen(["adb", "-s", device.serial, "shell", loop],
                                            stdout=subprocess.PIPE, text=True)
            threading.Thread(target=self._read, args=(to_mhz,), daemon=True).start()

    def _read(self, to_mhz: float) -> None:
        for line in self.process.stdout:
            parts = line.split()
            if len(parts) == 2 and all(p.isdigit() for p in parts):
                self.samples.append((int(parts[0]), int(parts[1]) / to_mhz))

    def __enter__(self) -> "ClockLog":
        return self

    def __exit__(self, *_: object) -> None:
        if self.process:
            self.process.terminate()

    def median(self, start: int, end: int) -> float | None:
        inside = [mhz for at, mhz in self.samples if start <= at <= end]
        return statistics.median(inside) if inside else None


def run_speed(device: Device, methods: list[str], allow_throttled: bool) -> None:
    for method in methods:
        before = device.cool_down()
        if ((before["thermalStatus"] or 0) >= MODERATE or before["powerSave"]) and not allow_throttled:
            raise BenchError(f"{device.model} is throttled or in battery saver, timings would be wrong: {before}. "
                             "Charge or cool it, or pass --allow-throttled for a trial run.")
        with device.clock_log() as clocks:
            device.instrument(method)
        lines = [json.loads(line) for line in device.shell(f"cat {REMOTE_OUT}/{method}.jsonl").splitlines() if line]
        for run in lines[1:]:
            if "startMs" in run and "endMs" in run:
                run["gpuMhz"] = clocks.median(run["startMs"], run["endMs"])
        record = {"device": lines[0], "before": before, "after": device.state(), "runs": lines[1:]}
        (device.out / f"{method}.json").write_text(json.dumps(record))


def run_render(device: Device, corpus: Path) -> None:
    """Renders and scores chain by chain; frames are deleted once scored, so little disk space is needed."""
    fr.ensure_ffmpeg()
    outcomes, scores, scoring = [], [], None
    samples = device.out / "samples"  # one picture per chain, to look at when a score is odd
    samples.mkdir(exist_ok=True)

    def score(holder: tempfile.TemporaryDirectory, frames: Path) -> None:
        with holder, SCORING:
            shutil.copy(min(frames.glob("*.png")), samples / f"{frames.name}.png")
            scores.extend(measure_quality(frames, corpus))

    with ThreadPoolExecutor(1) as background:
        for case in json.loads((device.out / "plan.json").read_text())["cases"]:
            # One process per chain: a driver that kills the GPU context takes the process with it.
            try:
                device.instrument("render", f"-e case {case['name']}")
                outcomes.append(json.loads(device.shell(f"cat {REMOTE_OUT}/render.json")))
            except BenchError as error:
                if "Process crashed" not in str(error):
                    raise  # A broken setup, such as a replaced test APK, says nothing about the shader.
                outcomes.append({"name": case["name"], "degraded": "the test process crashed"})
            if outcomes[-1]["degraded"] is None:
                if scoring:
                    scoring.result()
                holder = tempfile.TemporaryDirectory(dir=device.out)
                frames = Path(holder.name) / case["name"]
                device.adb("pull", f"{REMOTE_OUT}/out/{case['name']}", frames)
                scoring = background.submit(score, holder, frames)
            device.shell(f"rm -rf {REMOTE_OUT}/out {REMOTE_OUT}/render.json")
        if scoring:
            scoring.result()
    # Self-check: the same scoring path must give a perfect picture a near-perfect score.
    probe = device.out / "identity.png"
    reference = min((corpus / "master").glob("*.png"))
    shutil.copy(reference, probe)
    identity = _score(probe, reference)
    probe.unlink()
    (device.out / "render.json").write_text(json.dumps(outcomes))
    (device.out / "quality.json").write_text(json.dumps({"identity": identity, "scores": scores}))


# --- Quality -----------------------------------------------------------------

def _score(distorted: Path, reference: Path) -> dict[str, float]:
    # Both sides go through the BT.709 matrix the VMAF model was trained on.
    to_yuv = "scale=out_color_matrix=bt709:out_range=tv:flags=bicubic+accurate_rnd,format=yuv420p"
    models = r"version=vmaf_v0.6.1\\:name=vmaf|version=vmaf_v0.6.1neg\\:name=vmaf_neg"
    log = distorted.with_suffix(".json")
    _ffmpeg("-i", distorted, "-i", reference, "-lavfi",
            f"[0:v]{to_yuv}[d];[1:v]{to_yuv}[r];[d][r]libvmaf=model={models}:"
            f"feature=name=psnr|name=float_ssim:log_fmt=json:log_path={log}", "-f", "null", "-")
    pooled = json.loads(log.read_text())["pooled_metrics"]
    log.unlink()
    return {"vmaf": pooled["vmaf"]["mean"], "vmaf_neg": pooled["vmaf_neg"]["mean"],
            "ssim": pooled["float_ssim"]["mean"], "psnr_y": pooled["psnr_y"]["mean"]}


def measure_quality(frames: Path, corpus: Path) -> list[dict]:
    """Scores the rendered frames of one chain."""
    def one(file: Path) -> dict:
        condition, frame = file.stem.split("__")
        return {"name": frames.name, "condition": condition, "frame": frame,
                **_score(file, corpus / "master" / f"{frame}.png")}

    with ThreadPoolExecutor(6) as pool:
        return list(pool.map(one, sorted(frames.glob("*.png"))))


# --- Report ------------------------------------------------------------------

def interval(values: np.ndarray, seed: int = 0) -> tuple[float, float]:
    """95 % bootstrap interval of the mean over frames."""
    picks = np.random.default_rng(seed).integers(0, len(values), (BOOTSTRAP, len(values)))
    low, high = np.percentile(values[picks].mean(axis=1), (2.5, 97.5))
    return float(low), float(high)


def _reason(message: str) -> str:
    """First line of a failure plus the compiler's own error lines, without its warnings."""
    lines = message.splitlines()
    return " ".join([lines[0], *(line for line in lines[1:] if "error" in line.lower() or re.match(r"\S+: S\d", line))])[:300]


def _table(header: list[str], rows: list[list[str]]) -> list[str]:
    return ["| " + " | ".join(header) + " |", "| --- |" + " ---: |" * (len(header) - 1),
            *("| " + " | ".join(row) + " |" for row in rows), ""]


def quality_report(folder: Path, baseline: str) -> list[str]:
    path = folder / "quality.json"
    if not path.exists():
        return []
    data = json.loads(path.read_text())
    scores: dict[tuple[str, str], dict[str, dict]] = {}
    for row in data["scores"]:
        scores.setdefault((row["condition"], row["name"]), {})[row["frame"]] = row
    lines = [f"Scoring self-check, master against itself: VMAF-NEG {data['identity']['vmaf_neg']:.2f}.", ""]
    for condition in CONDITIONS:
        base = scores.get((condition, baseline))
        if not base:
            continue
        rows = []
        for (at, name), frames in scores.items():
            if at != condition:
                continue
            ids = sorted(frames.keys() & base.keys())
            means = [statistics.mean(frames[i][m] for i in ids) for m in METRICS]
            delta = np.array([frames[i]["vmaf_neg"] - base[i]["vmaf_neg"] for i in ids])
            low, high = interval(delta)
            rows.append((means[0], [name, f"{means[0]:.2f}", f"{delta.mean():+.2f} [{low:+.2f}, {high:+.2f}]",
                                    f"{means[1]:.2f}", f"{means[2]:.4f}", f"{means[3]:.2f}"]))
        rows.sort(key=lambda r: -r[0])
        lines += [f"### Quality, {condition} → 1080p, {len(base)} frames", "",
                  *_table(["Chain", "VMAF-NEG", f"Δ vs {baseline} [95 % CI]", "VMAF", "SSIM", "PSNR-Y"],
                          [r for _, r in rows])]
    for row in json.loads((folder / "render.json").read_text()):
        if row["degraded"]:
            lines += [f"**{row['name']} did not run:** {_reason(row['degraded'])}", ""]
    return lines


def speed_report(folder: Path, method: str) -> list[str]:
    path = folder / f"{method}.json"
    if not path.exists():
        return []
    record = json.loads(path.read_text())
    grouped: dict[tuple[str, str], list[dict]] = {}
    errors = []
    for run in record["runs"]:
        if "error" in run:
            errors.append(f"**{run['name']} @ {run['input']} failed:** {_reason(run['error'])}")
        else:
            grouped.setdefault((run["input"], run["name"]), []).append(run)
    before, after = record["before"], record["after"]
    lines = [f"{record['device']['renderer']}, {record['device']['gl']}. Battery {before['batteryPercent']} → "
             f"{after['batteryPercent']} %, {before['batteryC']} → {after['batteryC']} °C, "
             f"thermal status {before['thermalStatus']} → {after['thermalStatus']}, "
             f"{'charging' if before['charging'] else 'on battery'}.", ""]
    if before["powerSave"] or max(before["thermalStatus"] or 0, after["thermalStatus"] or 0) >= MODERATE:
        lines += ["**Trial run: battery saver or thermal throttling was active, do not quote these timings.**", ""]
    for label in sorted({key[0] for key in grouped}):
        rows = []
        for (at, name), runs in grouped.items():
            if at != label:
                continue
            medians = [statistics.median(r["msPerFrame"]) for r in runs]
            clocks = [r["gpuMhz"] for r in runs if r.get("gpuMhz")]
            clock = f"{statistics.median(clocks):.0f}" if clocks else "n/a"
            middle = statistics.median(medians)
            row = [name, f"{middle:.2f}", f"{min(medians):.2f}–{max(medians):.2f}"]
            if method == "paced":
                samples = [s for r in runs for s in r["msPerFrame"]]
                late = sum(s > runs[0]["periodMs"] for s in samples) / len(samples)
                row += [f"{np.percentile(samples, 95):.2f}", f"{late:.0%}", clock]
            else:
                timer = [t for r in runs for t in r["timerMs"]]
                row += [f"{statistics.median(timer):.2f}" if timer else "n/a", clock, str(runs[0]["passes"]), f"{runs[0]['graphBytes'] / 2**20:.0f}",
                        f"{statistics.median(r['firstFrameMs'] for r in runs):.0f}"]
            rows.append((middle, row))
        rows.sort(key=lambda r: r[0])
        if method == "paced":
            title = f"### Paced at {1000 / next(iter(grouped.values()))[0]['periodMs']:.2f} fps, {label} → 1080p"
            header = ["Chain", "Median ms", "Rounds", "p95 ms", "Over budget", "GPU MHz"]
        else:
            title = f"### Full load, {label} → 1080p"
            header = ["Chain", "ms/frame", "Rounds", "GPU timer ms", "GPU MHz", "Passes", "Graph MiB", "First frame ms"]
        lines += [title, "", *_table(header, [r for _, r in rows])]
    return lines + [line for error in sorted(set(errors)) for line in (error, "")]


def suspects(folders: list[Path]) -> list[str]:
    """Chains whose picture is worse on one GPU than on another: the driver ran them wrongly, so ignore their timings."""
    psnr: dict[str, dict[str, float]] = {}
    for folder in folders:
        if (folder / "quality.json").exists():
            scores: dict[str, list[float]] = {}
            for row in json.loads((folder / "quality.json").read_text())["scores"]:
                scores.setdefault(row["name"], []).append(row["psnr_y"])
            for name, values in scores.items():
                psnr.setdefault(name, {})[folder.name] = statistics.mean(values)
    return [f"**{name} is broken on {device}:** {value:.1f} dB PSNR, {max(devices.values()):.1f} dB on another device. "
            f"See `{device}/samples/{name}.png`."
            for name, devices in psnr.items() for device, value in devices.items()
            if value < max(devices.values()) - 1.0]


def write_report(folders: list[Path], out: Path, baseline: str) -> Path:
    lines = ["# Shader benchmark", ""]
    for warning in suspects(folders):
        lines += [warning, ""]
    for folder in folders:
        body = quality_report(folder, baseline) + speed_report(folder, "throughput") + speed_report(folder, "paced")
        lines += [f"## {folder.name}", "", *body]
    report = out / "report.md"
    report.write_text("\n".join(lines))
    return report


# --- Entry point -------------------------------------------------------------

def run(master: Path, out: Path, frames: int, serials: list[str], stages: list[str],
        only: str | None, rounds: int, allow_throttled: bool = False) -> Path:
    out.mkdir(parents=True, exist_ok=True)
    config = json.loads(CASES.read_text())
    if only:
        config["cases"] = [c for c in config["cases"] if re.search(only, c["name"]) or c["name"] == config["baseline"]]
    if not APK.exists():
        raise BenchError("build it first: ./gradlew :engine:engine-media3:assembleDebugAndroidTest")
    ids = build_corpus(master.resolve(), frames, out)
    shaders = out / "shaders"
    shutil.rmtree(shaders, ignore_errors=True)
    cases = _write_shaders(config, shaders)
    timed = lambda c: {"file": f"frames/{c}__{ids[len(ids) // 2]}.png", "label": c.split("-")[0] + "p"}
    plan = {"targetWidth": TARGET[0], "targetHeight": TARGET[1], "fps": FPS, "seed": 20261224,
            "throughputRounds": rounds, "pacedRounds": min(2, rounds), "pacedFrames": 48, "pacedWarmupFrames": 24,
            "skipAfterMs": 3000,
            "throughputInputs": [timed("540-crf27"), timed("720-crf27")],
            "pacedInputs": [timed("720-crf27")]}
    serials = serials or connected()
    if not serials:
        raise BenchError("no adb device")
    devices = [Device(serial, out) for serial in serials]

    def one(device: Device) -> None:
        started = time.monotonic()
        device.prepare(out, cases, shaders, plan)
        try:
            # Timing first, on a cool device; rendering heats it and is not timed.
            run_speed(device, [m for m in ("throughput", "paced") if m in stages], allow_throttled)
            if "render" in stages:
                run_render(device, out)
        finally:
            device.finish()
        print(f"{device.model}: done in {time.monotonic() - started:.0f} s", flush=True)

    with ThreadPoolExecutor(len(devices)) as pool:
        list(pool.map(one, devices))
    folders = [f for f in sorted(out.iterdir()) if (f / "plan.json").exists()]
    return write_report(folders, out, config["baseline"])
