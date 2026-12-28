#!/usr/bin/env python3
"""Manual APK build without Gradle: aapt2 + javac + d8.

Used where the Gradle daemon cannot run (its client/daemon socket
is blocked in this sandbox). Dependencies are resolved from the
prefetched local Maven repository; AARs are unpacked, manifests
merged with the SDK manifest merger, resources linked with aapt2,
and all classes dexed with d8. Produces build-manual/aligned.apk;
signing is done by build-manual.sh.

The dependency list mirrors app/build.gradle. Keep them in sync.
"""
import json
import os
import re
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile
from collections import deque

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
TC = os.environ.get("ANDROID_TOOLCHAIN",
                    os.path.expanduser("~/workspace/android-toolchain"))
LOCAL_MAVEN = os.path.join(TC, "local-maven")
BT = os.path.join(TC, "sdk/build-tools/36.0.0")
AJAR = os.path.join(TC, "sdk/platforms/android-36/android.jar")
JAVA_HOME = os.environ.get("JAVA_HOME", os.path.join(TC, "jdk"))
OUT = os.path.join(ROOT, "build-manual")
PACKAGE = "io.github.khys.camerareader"
VERSION_CODE = "4"
VERSION_NAME = "1.3"
MIN_SDK = "26"
TARGET_SDK = "36"
ABI = "arm64-v8a"

DIRECT_DEPS = [
    ("com.google.mlkit", "barcode-scanning", "17.3.0"),
    ("androidx.camera", "camera-core", "1.6.2"),
    ("androidx.camera", "camera-camera2", "1.6.2"),
    ("androidx.camera", "camera-lifecycle", "1.6.2"),
    ("androidx.camera", "camera-view", "1.6.2"),
]

# Multiplatform root artifacts are metadata-only jars; the real
# classes live in the -jvm variant reached via the module's
# available-at redirect (followed in deps_of). Exclude the root
# jar but still walk its dependencies so the -jvm variant is kept.
# (v0.1 excluded the root without following the redirect, so
# kotlinx.atomicfu.AtomicFU was missing and CameraX crashed.)
EXCLUDE = {
    ("org.jetbrains.kotlinx", "atomicfu"),
    ("org.jetbrains.kotlinx", "kotlinx-coroutines-core"),
    ("com.google.guava", "listenablefuture"),  # guava covers it
    ("androidx.tracing", "tracing-ktx"),  # merged into tracing-android
}

NS = {"m": "http://maven.apache.org/POM/4.0.0"}


def run(cmd, **kwargs):
    print("+", os.path.basename(cmd[0]), " ".join(cmd[1:3]), "...")
    result = subprocess.run(cmd, **kwargs)
    if result.returncode != 0:
        print(f"FAILED ({result.returncode}): {cmd[0]}",
              file=sys.stderr)
        sys.exit(result.returncode)


def artifact_path(g, a, v, ext):
    return os.path.join(LOCAL_MAVEN, g.replace(".", "/"), a, v,
                        f"{a}-{v}.{ext}")


def deps_of(g, a, v):
    deps = []
    module = artifact_path(g, a, v, "module")
    if os.path.exists(module):
        mod = json.load(open(module))
        for var in mod.get("variants", []):
            name = var["name"]
            # Kotlin multiplatform: the JVM variant is published as a
            # separate module via available-at. Follow that redirect
            # or the real classes (atomicfu-jvm, coroutines-core-jvm,
            # annotation-jvm) never enter the APK.
            if name in ("jvmApiElements-published",
                        "jvmRuntimeElements-published"):
                aa = var.get("available-at")
                if aa:
                    deps.append((aa["group"], aa["module"],
                                 aa["version"]))
                continue
            if not (name in ("apiElements", "runtimeElements",
                             "releaseApiElements",
                             "releaseRuntimeElements",
                             "androidApiElements",
                             "androidRuntimeElements")
                    or "ApiPublication" in name
                    or "RuntimePublication" in name):
                continue
            for d in var.get("dependencies", []):
                dv = (d.get("version") or {}).get("requires")
                if dv:
                    deps.append((d["group"], d["module"], dv))
        if deps:
            return deps
    pom = artifact_path(g, a, v, "pom")
    if not os.path.exists(pom):
        return deps
    root = ET.parse(pom).getroot()
    props = {}
    pel = root.find("m:properties", NS)
    if pel is not None:
        for c in pel:
            props[c.tag.split("}")[1]] = c.text or ""
    dm = {}
    for d in root.findall(
            ".//m:dependencyManagement/m:dependencies/m:dependency", NS):
        dg = d.findtext("m:groupId", None, NS)
        da = d.findtext("m:artifactId", None, NS)
        dv = d.findtext("m:version", None, NS)
        if dg and da and dv:
            dm[(dg, da)] = dv
    for d in root.findall("m:dependencies/m:dependency", NS):
        dg = d.findtext("m:groupId", None, NS)
        da = d.findtext("m:artifactId", None, NS)
        dv = d.findtext("m:version", None, NS)
        scope = d.findtext("m:scope", "compile", NS)
        optional = d.findtext("m:optional", "false", NS)
        if scope in ("test", "provided") or optional == "true":
            continue
        if not dv:
            dv = dm.get((dg, da))
        if not (dg and da and dv):
            continue
        for k, val in props.items():
            dv = dv.replace("${" + k + "}", val)
        if dv.startswith(("[", "(")) or "${" in dv:
            continue
        deps.append((dg, da, dv))
    return deps


def vkey(v):
    parts = re.split(r"[.\-]", v)
    return tuple((0, int(p)) if p.isdigit() else (1, p) for p in parts)


def resolve():
    seen = {}
    queue = deque(DIRECT_DEPS)
    while queue:
        g, a, v = queue.popleft()
        if (g, a) in EXCLUDE:
            # Skip the artifact itself but still walk dependencies
            # (multiplatform roots redirect to their -jvm variant).
            for dep in deps_of(g, a, v):
                queue.append(dep)
            continue
        if (g, a) in seen and vkey(seen[(g, a)]) >= vkey(v):
            continue
        seen[(g, a)] = v
        for dep in deps_of(g, a, v):
            queue.append(dep)
    resolved = []
    for (g, a), v in sorted(seen.items()):
        if os.path.exists(artifact_path(g, a, v, "aar")):
            resolved.append((g, a, v, "aar"))
        elif os.path.exists(artifact_path(g, a, v, "jar")):
            resolved.append((g, a, v, "jar"))
        else:
            # POM-only artifacts (BOMs) carry no code.
            print(f"skip pom-only {g}:{a}:{v}")
    return resolved


def main():
    if os.path.isdir(OUT):
        shutil.rmtree(OUT)
    os.makedirs(os.path.join(OUT, "gen"))
    os.makedirs(os.path.join(OUT, "classes"))
    os.makedirs(os.path.join(OUT, "dex"))
    os.makedirs(os.path.join(OUT, "libs"))

    deps = resolve()
    print(f"resolved {len(deps)} artifacts")

    class_jars = []
    res_dirs = []
    lib_manifests = []
    lib_packages = []
    native_libs = []
    asset_dirs = []
    service_files = {}

    for g, a, v, kind in deps:
        path = artifact_path(g, a, v, kind)
        if kind == "jar":
            class_jars.append(path)
            with zipfile.ZipFile(path) as zf:
                for name in zf.namelist():
                    if name.startswith("META-INF/services/"):
                        service_files.setdefault(name, b"")
                        service_files[name] += zf.read(name)
            continue
        dest = os.path.join(OUT, "libs", f"{a}-{v}")
        os.makedirs(dest)
        with zipfile.ZipFile(path) as zf:
            zf.extractall(dest)
        manifest = os.path.join(dest, "AndroidManifest.xml")
        if os.path.exists(manifest):
            lib_manifests.append(manifest)
            pkg = ET.parse(manifest).getroot().get("package")
            if pkg:
                lib_packages.append(pkg)
        classes = os.path.join(dest, "classes.jar")
        if os.path.exists(classes):
            class_jars.append(classes)
            with zipfile.ZipFile(classes) as zf:
                for name in zf.namelist():
                    if name.startswith("META-INF/services/"):
                        service_files.setdefault(name, b"")
                        service_files[name] += zf.read(name)
        libs_dir = os.path.join(dest, "libs")
        if os.path.isdir(libs_dir):
            for name in sorted(os.listdir(libs_dir)):
                if name.endswith(".jar"):
                    class_jars.append(os.path.join(libs_dir, name))
        res = os.path.join(dest, "res")
        if os.path.isdir(res) and os.listdir(res):
            res_dirs.append(res)
        jni = os.path.join(dest, "jni", ABI)
        if os.path.isdir(jni):
            for name in sorted(os.listdir(jni)):
                if name.endswith(".so"):
                    native_libs.append(os.path.join(jni, name))
        assets = os.path.join(dest, "assets")
        if os.path.isdir(assets) and os.listdir(assets):
            asset_dirs.append(assets)

    print(f"class jars {len(class_jars)}, res dirs {len(res_dirs)}, "
          f"native libs {len(native_libs)}, packages {len(lib_packages)}")

    # Merge manifests.
    print("[1/6] manifest merge")
    merger_cp = ":".join(
        os.path.join(dirpath, name)
        for dirpath, _, names in os.walk(
            os.path.join(TC, "sdk/cmdline-tools/latest/lib"))
        for name in names if name.endswith(".jar"))
    merged = os.path.join(OUT, "AndroidManifest.xml")
    run([os.path.join(JAVA_HOME, "bin/java"), "-cp", merger_cp,
         "com.android.manifmerger.Merger",
         "--main", os.path.join(
             ROOT, "app/src/main/AndroidManifest.xml"),
         "--libs", os.pathsep.join(lib_manifests),
         "--out", merged,
         "--property", f"PACKAGE={PACKAGE}",
         "--property", f"VERSION_CODE={VERSION_CODE}",
         "--property", f"VERSION_NAME={VERSION_NAME}",
         "--property", f"MIN_SDK_VERSION={MIN_SDK}",
         "--property", f"TARGET_SDK_VERSION={TARGET_SDK}"])

    # Compile resources: app first so its values win overlays.
    print("[2/6] aapt2 compile + link")
    res_zips = []
    all_res = [os.path.join(ROOT, "app/src/main/res")] + res_dirs
    for i, res in enumerate(all_res):
        zip_path = os.path.join(OUT, f"res-{i}.zip")
        run([os.path.join(BT, "aapt2"), "compile", "--dir", res,
             "-o", zip_path])
        res_zips.append(zip_path)
    unsigned = os.path.join(OUT, "unsigned.apk")
    link_cmd = [os.path.join(BT, "aapt2"), "link", "-o", unsigned,
                "-I", AJAR, "--manifest", merged,
                "--java", os.path.join(OUT, "gen"),
                "--min-sdk-version", MIN_SDK,
                "--target-sdk-version", TARGET_SDK,
                "--version-code", VERSION_CODE,
                "--version-name", VERSION_NAME,
                "--auto-add-overlay"]
    extra = sorted(set(lib_packages))
    if extra:
        link_cmd += ["--extra-packages", ":".join(extra)]
    for assets in asset_dirs:
        link_cmd += ["-A", assets]
    link_cmd += res_zips
    run(link_cmd)

    # Compile app sources + generated R classes.
    print("[3/6] javac")
    sources = []
    for base in (os.path.join(ROOT, "app/src/main/java"),
                 os.path.join(OUT, "gen")):
        for dirpath, _, names in os.walk(base):
            for name in names:
                if name.endswith(".java"):
                    sources.append(os.path.join(dirpath, name))
    sources_file = os.path.join(OUT, "sources.txt")
    with open(sources_file, "w") as f:
        f.write("\n".join(sorted(sources)))
    classpath = ":".join([AJAR] + class_jars)
    run([os.path.join(JAVA_HOME, "bin/javac"), "-encoding", "UTF-8",
         "-source", "17", "-target", "17",
         "-cp", classpath,
         "-d", os.path.join(OUT, "classes"),
         "@" + sources_file])

    # Dex everything.
    print("[4/6] d8")
    app_classes = []
    for dirpath, _, names in os.walk(os.path.join(OUT, "classes")):
        for name in names:
            if name.endswith(".class"):
                app_classes.append(os.path.join(dirpath, name))
    run([os.path.join(BT, "d8"), "--lib", AJAR,
         "--min-api", MIN_SDK,
         "--output", os.path.join(OUT, "dex")]
        + app_classes + class_jars)

    # Package dex, native libs and service files.
    print("[5/6] package")
    withdex = os.path.join(OUT, "withdex.apk")
    shutil.copy(unsigned, withdex)
    dex_files = sorted(
        name for name in os.listdir(os.path.join(OUT, "dex"))
        if name.endswith(".dex"))
    print("dex files:", dex_files)
    with zipfile.ZipFile(withdex, "a", zipfile.ZIP_DEFLATED) as zf:
        for name in dex_files:
            zf.write(os.path.join(OUT, "dex", name), name)
        for name, data in sorted(service_files.items()):
            zf.writestr(name, data)
    if native_libs:
        with zipfile.ZipFile(withdex, "a", zipfile.ZIP_STORED) as zf:
            for lib in native_libs:
                zf.write(lib, f"lib/{ABI}/{os.path.basename(lib)}")

    print("[6/6] zipalign")
    aligned = os.path.join(OUT, "aligned.apk")
    run([os.path.join(BT, "zipalign"), "-f", "-p", "4",
         withdex, aligned])
    print("aligned apk:", aligned, os.path.getsize(aligned), "bytes")


if __name__ == "__main__":
    main()
