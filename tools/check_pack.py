"""Checks a furniture pack without the game: compiles it with the mod's own code and lists what is wrong.

    python tools/check_pack.py examples/example_furniture           # any pack folder (docs/PACKS.md)
    python tools/check_pack.py <pack> --out <folder>                # and keep the blockstates, models and hitboxes it makes

A pack may change the mod's own furniture and use its models; models of other mods can't be looked up here.
Needs the mod built (gradlew build). Exits 1 if the pack has problems.
"""
import argparse
import glob
import os
import subprocess
import sys
import tempfile

import jdk

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("pack")
    ap.add_argument("--out")
    a = ap.parse_args()
    classes = os.path.join(ROOT, "build", "classes", "java", "main")
    gson = glob.glob(os.path.expanduser("~/.gradle/caches/**/gson-2.1*.jar"), recursive=True)
    if not os.path.isdir(classes) or not gson:
        raise SystemExit("build the mod first: gradlew build")
    with tempfile.TemporaryDirectory() as tmp:
        return subprocess.run([jdk.java(), "-cp", classes + os.pathsep + gson[0], "com.rinkynooble.modernfurniturefixed.compile.BuildFurniture",
                               a.pack, a.out or tmp, os.path.join(ROOT, "src", "main", "resources")]).returncode


if __name__ == "__main__":
    sys.exit(main())
