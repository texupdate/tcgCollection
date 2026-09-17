#!/usr/bin/env python3
"""
Sincroniza seed e imagens locais para o app Android offline.

Uso:
    python outros/sync_android_offline_assets.py
"""

import shutil
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent.parent
SEED_SOURCE = BASE_DIR / "shared" / "offline_seed" / "offline_seed.json"
SEED_TARGET = BASE_DIR / "android-offline" / "app" / "src" / "main" / "assets" / "offline_seed.json"
CARDS_SOURCE = BASE_DIR / "static" / "cards"
LEGACY_CARDS_SOURCE = BASE_DIR / "outros" / "project_model" / "Card Images"
CARDS_TARGET = BASE_DIR / "android-offline" / "app" / "src" / "offline" / "assets" / "cards"


def copy_seed():
    if not SEED_SOURCE.exists():
        raise FileNotFoundError(f"Seed nao encontrada: {SEED_SOURCE}")

    SEED_TARGET.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(SEED_SOURCE, SEED_TARGET)
    print(f"Seed copiada para: {SEED_TARGET}")


def sync_cards():
    CARDS_TARGET.mkdir(parents=True, exist_ok=True)

    source_dirs = [path for path in [CARDS_SOURCE, LEGACY_CARDS_SOURCE] if path.exists()]
    if not source_dirs:
        print("Nenhuma pasta de imagens encontrada (static/cards ou outros/project_model/Card Images).")
        return 0

    copied = 0
    for source_dir in source_dirs:
        print(f"Origem de imagens: {source_dir}")
        for source_file in source_dir.rglob("*"):
            if not source_file.is_file():
                continue

            # Mantemos apenas o nome final do arquivo para simplificar o lookup por pass code.
            target_file = CARDS_TARGET / source_file.name
            shutil.copy2(source_file, target_file)
            copied += 1

    print(f"Imagens sincronizadas: {copied}")
    return copied


def main():
    print("=" * 60)
    print("Sincronizacao Android Offline")
    print("=" * 60)
    copy_seed()
    sync_cards()
    print("Concluido.")


if __name__ == "__main__":
    main()
