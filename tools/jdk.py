"""Finds a Java 17 or newer: JAVA_HOME if it is one, else an installed Temurin."""
import glob
import os
import re


def java():
    homes = [os.environ.get("JAVA_HOME", "")] + sorted(glob.glob(r"C:\Program Files\Eclipse Adoptium\jdk-17*")) + sorted(glob.glob("/usr/lib/jvm/*17*"))
    for home in homes:
        release = os.path.join(home, "release")
        if home and os.path.exists(release):
            with open(release, encoding="utf-8") as fh:
                version = re.search(r'JAVA_VERSION="(\d+)', fh.read())
            if version and int(version.group(1)) >= 17:
                return os.path.join(home, "bin", "java")
    raise SystemExit("no Java 17 found: set JAVA_HOME")
