"""Tests the built mod on a headless server: two runs on one world, about a minute and a half, 1.2 GB.

    python tools/servertest.py              # build/libs' newest jar: play, then restart
    python tools/servertest.py --compare    # every block state against 1.0.2's: what a player would notice has changed

A server of its own in research/server (Forge's libraries are linked from ABZA's test server), with this mod, the test mod
(src/verify, gradlew reobfVerifyJar), the example pack as a zip, ABZA's T7 pack if it is there, and a pack with mistakes in it.
It takes turns with ABZA's headless tests (their lock) and won't start while the game runs. Exits 0 on a pass, 3 when held.
"""
import argparse
import glob
import json
import os
import re
import shutil
import subprocess
import sys
import threading
import time
import zipfile

import jdk

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ABZA = os.path.join(os.path.dirname(ROOT), "abza4")
LCTEST = os.path.join(ABZA, "research", "lctest")
LOCK = os.path.join(LCTEST, "run.lock")
SERVER = os.path.join(ROOT, "research", "server")
UMBRA = os.environ.get("MFF_UMBRA_PACK", "")
OLD_JAR = os.path.join(ROOT, "libs", "modern-furniture-fixed-1.0.2.jar")
# Errors that the packs with mistakes, and the login check with other packs, are there to cause.
EXPECTED = ("MFFTEST", "with_mistakes", "a_corrupt.zip", "Furniture broken:", "Furniture minecraft:stone is left out", "Furniture minecraft:clock is left out", "Furniture mdm:foyer_bench_dark is left as it was",
            "Channels [mdm:furniture_packs] rejected", "No key layers in MapLike")


def game_open():
    return "javaw.exe" in subprocess.run(["tasklist", "/FI", "IMAGENAME eq javaw.exe", "/NH"], capture_output=True, text=True).stdout.lower()


def running(pid):
    return f'"{pid}"' in subprocess.run(["tasklist", "/FI", f"PID eq {pid}", "/NH", "/FO", "CSV"], capture_output=True, text=True).stdout


def lock():
    told = False
    while True:
        try:
            fd = os.open(LOCK, os.O_CREAT | os.O_EXCL | os.O_WRONLY)
            os.write(fd, f"pid {os.getpid()}, {time.strftime('%H:%M:%S')}, from {ROOT}".encode())
            os.close(fd)
            return
        except FileExistsError:
            try:
                with open(LOCK, encoding="utf-8") as fh:
                    held = fh.read()
            except OSError:
                continue
            pid = re.match(r"pid (\d+)", held)
            if held.endswith("from " + ROOT) and pid and not running(pid.group(1)):
                os.remove(LOCK)     # a run of this tool's that was cut off
                continue
            if not told:
                print("waiting for another headless run:", held, flush=True)
                told = True
            time.sleep(5)


def server_files(jar):
    os.makedirs(SERVER, exist_ok=True)
    for folder, _, names in os.walk(os.path.join(LCTEST, "libraries")):
        out = os.path.join(SERVER, os.path.relpath(folder, LCTEST))
        os.makedirs(out, exist_ok=True)
        for name in names:
            if not os.path.exists(os.path.join(out, name)):
                try:
                    os.link(os.path.join(folder, name), os.path.join(out, name))
                except OSError:
                    shutil.copyfile(os.path.join(folder, name), os.path.join(out, name))
    for name in ("mods", "world", "logs", "config", "crash-reports", "furniture_packs"):
        shutil.rmtree(os.path.join(SERVER, name), ignore_errors=True)
    os.makedirs(os.path.join(SERVER, "mods"))
    shutil.copy2(jar, os.path.join(SERVER, "mods"))
    shutil.copy2(glob.glob(os.path.join(ROOT, "build", "verify", "*-verify.jar"))[0], os.path.join(SERVER, "mods"))
    with open(os.path.join(SERVER, "eula.txt"), "w") as fh:
        fh.write("eula=true\n")
    with open(os.path.join(SERVER, "server.properties"), "w") as fh:
        fh.write("level-type=minecraft\\:flat\nonline-mode=false\nspawn-protection=0\nserver-port=25731\nmax-tick-time=-1\nview-distance=4\n"
                 "simulation-distance=4\nspawn-monsters=false\nspawn-animals=false\nspawn-npcs=false\n")


def model(top, texture="example:block/brass"):
    """A box as wide as a block, `top` pixels high."""
    side = {"texture": "#all"}
    return json.dumps({"textures": {"all": texture}, "elements": [{"from": [0, 0, 0], "to": [16, top, 16],
                                                                 "faces": {s: side for s in ("north", "east", "south", "west", "up", "down")}}]})


def write(folder, files):
    for path, text in files.items():
        target = os.path.join(folder, *path.split("/"))
        os.makedirs(os.path.dirname(target), exist_ok=True)
        with open(target, "w", encoding="utf-8") as fh:
            fh.write(text)


def packs():
    folder = os.path.join(SERVER, "furniture_packs")
    os.makedirs(folder)
    # First by name, so that a pack after it shows whether it stops the rest: a zip that isn't one.
    with open(os.path.join(folder, "a_corrupt.zip"), "w") as fh:
        fh.write("not a zip")
    with zipfile.ZipFile(os.path.join(folder, "from_a_mac.ZIP"), "w") as z:
        z.writestr("__MACOSX/my_pack/._data", "")
        z.writestr("my_pack/data/mac/furniture/block.json", '{"model": "example:block/stool"}')
    write(os.path.join(folder, "empty_with_mistakes"), {"readme.txt": "no data, no assets"})
    write(os.path.join(folder, "order_1"), {
        "data/order/furniture/thing.json": "{}",
        "data/order/furniture/ghost.json": '{"model": "order:block/thing", "passable": true}',
        "assets/order/models/block/thing.json": model(6),
        "assets/order/lang/en_us.json": '{"order.first": "1", "order.both": "first", "block.order.ghost": "Phantom"}'})
    write(os.path.join(folder, "order_2"), {
        "data/order/furniture/kitchen/shelf.json": '{"model": "order:block/thing", "storage": {"title": "Pantry"}}',
        "data/example/furniture/stool.json": '{"light": 3}',
        "assets/order/models/block/thing.json": model(12),
        "assets/order/lang/en_us.json": '{"order.second": "2", "order.both": "second"}'})
    example = os.path.join(ROOT, "examples", "example_furniture")
    with zipfile.ZipFile(os.path.join(folder, "example_furniture.zip"), "w") as z:
        for base, _, names in os.walk(example):
            for name in names:
                path = os.path.join(base, name)
                z.write(path, os.path.relpath(path, os.path.dirname(example)))
    shutil.copytree(UMBRA or os.path.join(ABZA, "wip", "furniture_packs", "abza_umbra"), os.path.join(folder, "abza_umbra"))
    broken = {
        "data/broken/furniture/unknown_field.json": '{"stroage": {}}',
        "data/broken/furniture/no_such_sound.json": '{"model": "example:block/stool", "sound": "nothing_like_it"}',
        "data/broken/furniture/not_json.json": '{"light": ',
        "data/broken/furniture/no_model.json": '{}',
        "data/broken/furniture/good.json": '{"model": "example:block/stool", "recipe": false}',
        "data/broken/furniture/_materials.json": '{"_note": "x", "broken:block/bad": "mettal", "minecraft:block/stone": "metal", "broken:block/right": "metal"}',
        "data/broken/furniture/_tabs.json": '{"_note": "x", "empty": {"name": "Empty"}, "right": {"name": "Right", "icon": "no_such_item", "items": ["good"]}}',
        "data/Upper/furniture/capital.json": '{"model": "example:block/stool"}',
        "data/boxes/furniture/crate.json": '{"model": "example:block/stool", "storage": {"rows": 3}}',
        "data/later/furniture/thing.json": '{"model": "example:block/stool"}',
        "data/minecraft/furniture/stone.json": '{"model": "example:block/stool"}',
        "data/minecraft/furniture/clock.json": '{"model": "example:block/stool"}',
        "data/mdm/furniture/pouf.json": '{"model": "broken:block/wide"}',
        "assets/broken/models/block/wide.json": model(16).replace("[16, 16, 16]", "[32, 16, 16]").replace("[0, 0, 0]", "[-16, 0, 0]"),
        "data/mdm/furniture/foyer_bench.json": '{"recipe": false, "drops": false, "tools": ["axe"], "storage": false, "mounts": {"floor": {}, "wall": {}}}',
        "data/mdm/furniture/foyer_bench_dark.json": '{"sound": "nothing_like_it", "light": 5}',
        "data/broken/loot_tables/blocks/good.json": '{"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "broken:good"}]}]}',
        "data/mdm/furniture/boxes.json": '{"light": 4, "storage": {"rows": 6}}'}
    write(os.path.join(folder, "with_mistakes"), broken)


def set_rows(name, rows):
    """Changes a storage size in the world's settings, as a server's owner would."""
    path = os.path.join(SERVER, "world", "serverconfig", "mdm-server.toml")
    with open(path, encoding="utf-8") as fh:
        text, count = re.subn(rf'("{name}" = )\d', rf"\g<1>{rows}", fh.read())
    if count != 1:
        print(f"{name} is {count} times in {path}")
    with open(path, "w", encoding="utf-8") as fh:
        fh.write(text)


def boot(phase, wait=200):
    args = glob.glob(os.path.join(SERVER, "libraries", "net", "minecraftforge", "forge", "*", "win_args.txt"))[0]
    p = subprocess.Popen([jdk.java(), "-Xmx1200M", "-XX:+UseSerialGC", f"-Dmffverify={phase}", "@" + os.path.relpath(args, SERVER), "nogui"],
                         cwd=SERVER, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, stdin=subprocess.PIPE, text=True, encoding="utf-8", errors="replace")
    lines, stopped, start = [], "", time.time()
    reader = threading.Thread(target=lambda: lines.extend(p.stdout), daemon=True)
    reader.start()
    while p.poll() is None:
        time.sleep(1)
        if time.time() - start > wait:
            stopped = "it took too long"
        elif int(time.time() - start) % 5 == 0 and game_open():
            stopped = "the game was opened"
        if stopped:
            p.kill()
    reader.join(5)
    with open(os.path.join(SERVER, phase + ".log"), "w", encoding="utf-8") as fh:
        fh.writelines(lines)
    return lines, stopped, time.time() - start


def show(phase, lines, stopped, took):
    """The failed checks, and errors in the log that the pack with mistakes doesn't explain."""
    result = next((ln.split("MFFTEST ", 1)[1].strip() for ln in lines if "MFFTEST RESULT" in ln), "no result")
    bad = [ln.strip() for ln in lines if re.search(r"/ERROR\]|/FATAL\]|Exception", ln) and not any(known in ln for known in EXPECTED)]
    good = "RESULT pass" in result and not bad and not stopped
    print(f"== {phase}, {took:.0f} s: {result}" + (f" ({stopped})" if stopped else ""))
    print("".join(ln[ln.index("MFFTEST"):][:400].strip() + "\n" for ln in lines if "MFFTEST FAIL" in ln), end="")
    print("\n".join(bad[:15]))
    return good


def compare():
    """Dumps every state of 1.0.2 and of this build, and says which properties differ, by block."""
    dumps = []
    for jar in (OLD_JAR, newest()):
        server_files(jar)
        lines, stopped, took = boot("dump")
        if not show("dump of " + os.path.basename(jar), lines, stopped, took):
            return False
        with open(os.path.join(SERVER, "dump.json"), encoding="utf-8") as fh:
            dumps.append(json.load(fh))
    old, new = dumps
    print("blocks that came or went:", sorted(old.keys() ^ new.keys()))
    changed = {}
    for block in old.keys() & new.keys():
        a, b = old[block], new[block]
        if a.keys() != b.keys():
            changed.setdefault(f"states {sorted(a.keys() ^ b.keys())[:2]}", []).append(block)
        for state in a.keys() & b.keys():
            if a[state] == b[state]:
                continue
            for x, y in zip(str(a[state]).split(" | "), str(b[state]).split(" | ")):
                if x != y:
                    name = x.split(" ")[0]
                    what = f"{state}: {x} -> {y}" if state in ("sound", "default", "item", "resistance") else name if name in ("shape", "collides", "tags") else f"{x} -> {y}"
                    changed.setdefault(what, set()).add(block) if isinstance(changed.get(what, set()), set) else None
    for what, blocks in sorted(changed.items(), key=lambda kv: -len(kv[1])):
        print(f"{len(blocks):4} {what[:200]}: {', '.join(sorted(b[4:] for b in blocks)[:12])}")
    return True


def newest():
    return max((j for j in glob.glob(os.path.join(ROOT, "build", "libs", "modern-furniture-fixed-*.jar"))), key=os.path.getmtime)


def main():
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    ap = argparse.ArgumentParser()
    ap.add_argument("--compare", action="store_true")
    a = ap.parse_args()
    if game_open():
        print("HELD: the game is open")
        return 3
    lock()
    try:
        if a.compare:
            return 0 if compare() else 1
        server_files(newest())
        packs()
        good = show("play", *boot("play"))
        set_rows("boxes:crate", 5)
        return 0 if show("restart", *boot("restart")) and good else 1
    finally:
        os.remove(LOCK)


if __name__ == "__main__":
    sys.exit(main())
