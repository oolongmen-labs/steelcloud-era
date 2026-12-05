#!/usr/bin/env python3
"""准备 Create 兼容编译所需的类路径。

背景：Create Fabric 的发布 jar 是 intermediary 命名，而本工程用 Yarn named 编译；
它又把 Ponder / Registrate / Flywheel / Porting Lib 全部塞进 META-INF/jars。

所以这里做三件事：
  1. 下载 Create jar（版本钉死）；
  2. 用 tiny-remapper 把外层 jar 从 intermediary 重映射到 named；
  3. 解出内嵌 jar，逐个同样重映射，供 javac 解析父类链。

产物：<out>/named/*.jar，直接作为 compileOnly 文件树使用。
整个过程只在开发机构建期跑一次，产物缓存，第二次构建会跳过。

用法:
    python3 tools/prepare_create_compat.py <out-dir>
"""
from __future__ import annotations

import os
import shutil
import subprocess
import sys
import urllib.request
import zipfile
from pathlib import Path

CREATE_VERSION = "6.0.8.1+build.1744-mc1.20.1"
CREATE_URL = (
    "https://cdn.modrinth.com/data/Xbc0uyRg/versions/HAqwA6X1/"
    "create-fabric-6.0.8.1%2Bbuild.1744-mc1.20.1.jar"
)
YARN_JAR = (
    "https://maven.fabricmc.net/net/fabricmc/yarn/1.20.1+build.10/"
    "yarn-1.20.1+build.10-v2.jar"
)
TOOL_URLS = {
    "tiny-remapper-0.15.0.jar": "https://maven.fabricmc.net/net/fabricmc/tiny-remapper/0.15.0/tiny-remapper-0.15.0.jar",
    "mapping-io-0.8.0.jar": "https://repo1.maven.org/maven2/net/fabricmc/mapping-io/0.8.0/mapping-io-0.8.0.jar",
    "asm-9.6.jar": "https://repo1.maven.org/maven2/org/ow2/asm/asm/9.6/asm-9.6.jar",
    "asm-commons-9.6.jar": "https://repo1.maven.org/maven2/org/ow2/asm/asm-commons/9.6/asm-commons-9.6.jar",
    "asm-tree-9.6.jar": "https://repo1.maven.org/maven2/org/ow2/asm/asm-tree/9.6/asm-tree-9.6.jar",
    "asm-analysis-9.6.jar": "https://repo1.maven.org/maven2/org/ow2/asm/asm-analysis/9.6/asm-analysis-9.6.jar",
    "asm-util-9.6.jar": "https://repo1.maven.org/maven2/org/ow2/asm/asm-util/9.6/asm-util-9.6.jar",
}


def download(url: str, target: Path) -> None:
    if target.exists() and target.stat().st_size > 0:
        return
    target.parent.mkdir(parents=True, exist_ok=True)
    print(f"[create-compat] download {target.name}")
    tmp = target.with_suffix(target.suffix + ".part")
    with urllib.request.urlopen(url, timeout=120) as resp, open(tmp, "wb") as out:
        shutil.copyfileobj(resp, out)
    tmp.rename(target)


def remap(java: str, tool_cp: str, mappings: Path, src: Path, dst: Path) -> None:
    dst.parent.mkdir(parents=True, exist_ok=True)
    cmd = [
        java, "-cp", tool_cp, "net.fabricmc.tinyremapper.Main",
        str(src), str(dst), str(mappings), "intermediary", "named",
    ]
    result = subprocess.run(cmd, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    if result.returncode != 0:
        print(result.stdout[-2000:])
        raise SystemExit(f"[create-compat] remap failed: {src.name}")


def main() -> None:
    out = Path(sys.argv[1] if len(sys.argv) > 1 else "build/create-compat").resolve()
    named = out / "named"
    done_marker = named / ".ready"
    if done_marker.exists():
        print(f"[create-compat] cached -> {named}")
        return

    cache = out / "cache"
    cache.mkdir(parents=True, exist_ok=True)
    tools = out / "tools"
    tools.mkdir(parents=True, exist_ok=True)

    java = shutil.which("java")
    if not java:
        home = os.environ.get("JAVA_HOME")
        if home:
            java = str(Path(home) / "bin" / "java")
    if not java:
        raise SystemExit("[create-compat] 找不到 java，请设置 JAVA_HOME")

    for name, url in TOOL_URLS.items():
        download(url, tools / name)

    yarn_jar = cache / "yarn-mappings.jar"
    download(YARN_JAR, yarn_jar)
    mappings = cache / "mappings.tiny"
    if not mappings.exists():
        with zipfile.ZipFile(yarn_jar) as zf:
            with zf.open("mappings/mappings.tiny") as src, open(mappings, "wb") as dst:
                shutil.copyfileobj(src, dst)

    create_jar = cache / f"create-fabric-{CREATE_VERSION}.jar"
    download(CREATE_URL, create_jar)

    tool_cp = os.pathsep.join(str(tools / name) for name in TOOL_URLS)
    remapped = cache / "create-named.jar"
    if not remapped.exists():
        remap(java, tool_cp, mappings, create_jar, remapped)

    named.mkdir(parents=True, exist_ok=True)
    shutil.copy2(remapped, named / remapped.name.replace("-named", ""))

    nested_dir = cache / "nested"
    nested_dir.mkdir(exist_ok=True)
    with zipfile.ZipFile(create_jar) as zf:
        for entry in zf.namelist():
            if entry.startswith("META-INF/jars/") and entry.endswith(".jar"):
                target = nested_dir / Path(entry).name
                if not target.exists():
                    with zf.open(entry) as src, open(target, "wb") as dst:
                        shutil.copyfileobj(src, dst)

    for jar in sorted(nested_dir.glob("*.jar")):
        dst = named / jar.name
        if not dst.exists():
            remap(java, tool_cp, mappings, jar, dst)

    done_marker.write_text(CREATE_VERSION, encoding="utf-8")
    print(f"[create-compat] ready -> {named} ({len(list(named.glob('*.jar')))} jars)")


if __name__ == "__main__":
    main()
