#!/usr/bin/env python3
"""Test and build an unsigned APK with the Android SDK and a JDK. No network or signing key."""
import os
import subprocess
import tempfile
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent
SDK = os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT")
if not SDK:
    raise SystemExit("Set ANDROID_HOME to your Android SDK directory.")
TOOLS = Path(SDK) / "build-tools" / "34.0.0"
ANDROID = Path(SDK) / "platforms" / "android-34" / "android.jar"
SUFFIX = ".exe" if os.name == "nt" else ""
AAPT = TOOLS / ("aapt2" + SUFFIX)
ALIGN = TOOLS / ("zipalign" + SUFFIX)
D8 = TOOLS / "lib" / "d8.jar"
for dependency in [ANDROID, AAPT, D8, ALIGN]:
    if not dependency.is_file():
        raise SystemExit("Missing Android SDK file: " + str(dependency))


def run(*args):
    subprocess.run(list(map(str, args)), cwd=ROOT, check=True)


def java_zip(file, base):
    with zipfile.ZipFile(file, "w") as jar:
        for item in sorted(base.rglob("*.class")):
            jar.write(item, item.relative_to(base).as_posix())


def build():
    output = ROOT / "out"
    output.mkdir(exist_ok=True)
    dest = output / "Aspect-unsigned.apk"
    with tempfile.TemporaryDirectory(prefix="aspect-", dir=output) as temp:
        stage = Path(temp)
        test, gen, classes, dex = [stage / d for d in ("test", "gen", "classes", "dex")]
        for path in (test, gen, classes, dex):
            path.mkdir()
        pure = ["Clip", "FeedStore", "PlaybackStats", "CodecSelector", "Spring", "SubtitleParser"]
        javac = ("javac", "-encoding", "UTF-8", "--release", "11", "-classpath", ANDROID)
        run(*javac, "-d", test, *["src/app/aspect/local/" + n + ".java" for n in pure],
            "tests/CoreUnitTests.java")
        run("java", "-cp", os.pathsep.join(map(str, [test, ANDROID])), "CoreUnitTests")
        res = stage / "res.zip"
        apk = stage / "base.apk"
        run(AAPT, "compile", "--dir", "res", "-o", res)
        run(AAPT, "link", "-I", ANDROID, "--manifest", "AndroidManifest.xml",
            "--java", gen, "-o", apk, res)
        run(*javac, "-d", classes, *sorted((ROOT / "src").rglob("*.java")),
            *sorted(gen.rglob("*.java")))
        jar = stage / "classes.jar"
        java_zip(jar, classes)
        run("java", "-cp", D8, "com.android.tools.r8.D8", "--min-api", "26",
            "--lib", ANDROID, "--output", dex, jar)
        with zipfile.ZipFile(apk, "a") as zf:
            for source in [*sorted(dex.glob("*.dex")), *sorted((ROOT / "assets/samples").glob("*.mp4"))]:
                is_dex = source.suffix == ".dex"
                name = source.name if is_dex else source.relative_to(ROOT).as_posix()
                info = zipfile.ZipInfo(name, (1980, 1, 1, 0, 0, 0))
                info.create_system = 3
                info.external_attr = 0o100644 << 16
                zf.writestr(info, source.read_bytes(),
                            zipfile.ZIP_DEFLATED if is_dex else zipfile.ZIP_STORED)
        aligned = stage / "aligned.apk"
        run(ALIGN, "-p", "4", apk, aligned)
        run(ALIGN, "-c", "4", aligned)
        aligned.replace(dest)
    print("Unsigned APK:", dest)


if __name__ == "__main__":
    build()
