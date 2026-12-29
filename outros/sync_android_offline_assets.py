#!/usr/bin/env python3
"""
Copia a seed exportada (shared/offline_seed/offline_seed.json) para os assets do
app Android offline (android-offline/app/src/main/assets/offline_seed.json).

Valida o JSON antes de copiar e confere a copia por SHA-256. Se o asset de destino
ja existir e for diferente, cria um backup com timestamp em shared/offline_seed/backup/.

Uso:
    python outros/sync_android_offline_assets.py
"""

import hashlib
import json
import shutil
import sys
from datetime import datetime
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent.parent
SOURCE = BASE_DIR / "shared" / "offline_seed" / "offline_seed.json"
TARGET = BASE_DIR / "android-offline" / "app" / "src" / "main" / "assets" / "offline_seed.json"
BACKUP_DIR = BASE_DIR / "shared" / "offline_seed" / "backup"


def sha256(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def validate(path: Path) -> dict:
    payload = json.loads(path.read_text(encoding="utf-8"))
    if not isinstance(payload.get("collections"), list) or not isinstance(payload.get("cards"), list):
        raise ValueError("Seed invalida: esperado 'collections' e 'cards' como listas")
    if not payload["collections"] or not payload["cards"]:
        raise ValueError("Seed invalida: colecoes/cartas vazias")

    collection_ids = {c["id"] for c in payload["collections"]}
    if len(collection_ids) != len(payload["collections"]):
        raise ValueError("Seed invalida: ids de colecoes duplicados")
    orphans = [c["id"] for c in payload["cards"] if c["collection_id"] not in collection_ids]
    if orphans:
        raise ValueError(f"Seed invalida: {len(orphans)} cartas com collection_id inexistente")
    if len({c["id"] for c in payload["cards"]}) != len(payload["cards"]):
        raise ValueError("Seed invalida: ids de cartas duplicados")
    sets = payload.get("pokemon_sets", [])
    cards = payload.get("pokemon_cards", [])
    if not isinstance(sets, list) or not isinstance(cards, list):
        raise ValueError("Seed Pokemon invalida: esperado listas")
    ids = {item["id"] for item in sets}
    if (len(ids) != len(sets) or len({item["id"] for item in cards}) != len(cards)
            or any(item["set_id"] not in ids for item in cards)):
        raise ValueError("Seed Pokemon invalida: IDs duplicados ou carta orfa")
    return payload


def main() -> int:
    if not SOURCE.exists():
        print(f"Arquivo de origem nao encontrado: {SOURCE}")
        print("Execute antes: python outros/export_offline_seed.py")
        return 1

    payload = validate(SOURCE)

    TARGET.parent.mkdir(parents=True, exist_ok=True)
    if TARGET.exists() and sha256(TARGET) != sha256(SOURCE):
        BACKUP_DIR.mkdir(parents=True, exist_ok=True)
        stamp = datetime.now().strftime("%Y%m%d_%H%M%S")
        backup = BACKUP_DIR / f"assets_offline_seed.{stamp}.json"
        shutil.copy2(TARGET, backup)
        print(f"Backup do asset anterior: {backup}")

    shutil.copy2(SOURCE, TARGET)

    if sha256(SOURCE) != sha256(TARGET):
        print("ERRO: copia divergente apos sincronizacao")
        return 1

    print("=" * 60)
    print("Assets Android sincronizados com sucesso")
    print(f"Origem:  {SOURCE}")
    print(f"Destino: {TARGET}")
    print(f"Colecoes: {len(payload['collections'])}")
    print(f"Cartas: {len(payload['cards'])}")
    print(f"SHA-256: {sha256(TARGET)}")
    print("=" * 60)
    return 0


if __name__ == "__main__":
    sys.exit(main())
