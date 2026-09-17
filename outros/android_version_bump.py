#!/usr/bin/env python3
"""
Incrementa a versao do app Android offline (patch) e versionCode.

Uso:
    python outros/android_version_bump.py
"""

from pathlib import Path

VERSION_FILE = Path(__file__).resolve().parent.parent / "android-offline" / "version.properties"


def read_props(path: Path) -> dict[str, str]:
    props: dict[str, str] = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        key, value = line.split("=", 1)
        props[key.strip()] = value.strip()
    return props


def write_props(path: Path, props: dict[str, str]) -> None:
    content = "\n".join([
        f"VERSION_NAME={props['VERSION_NAME']}",
        f"VERSION_CODE={props['VERSION_CODE']}",
        "",
    ])
    path.write_text(content, encoding="utf-8")


def bump_patch(version: str) -> str:
    parts = version.split(".")
    if len(parts) != 3:
        raise ValueError(f"VERSION_NAME invalida: {version}")

    major, minor, patch = (int(p) for p in parts)
    patch += 1
    return f"{major}.{minor}.{patch}"


def main() -> None:
    if not VERSION_FILE.exists():
        raise FileNotFoundError(f"Arquivo nao encontrado: {VERSION_FILE}")

    props = read_props(VERSION_FILE)
    current_name = props.get("VERSION_NAME", "0.0.1")
    current_code = int(props.get("VERSION_CODE", "1"))

    next_name = bump_patch(current_name)
    next_code = current_code + 1

    props["VERSION_NAME"] = next_name
    props["VERSION_CODE"] = str(next_code)
    write_props(VERSION_FILE, props)

    print("=" * 60)
    print("Versao Android atualizada")
    print(f"VERSION_NAME: {current_name} -> {next_name}")
    print(f"VERSION_CODE: {current_code} -> {next_code}")
    print(f"Arquivo: {VERSION_FILE}")
    print("=" * 60)


if __name__ == "__main__":
    main()
