#!/usr/bin/env python3
"""
Exporta dados do banco Flask para a seed local do app Android.

Uso:
    python outros/export_offline_seed.py
"""

import argparse
import json
import os
import re
import sys
import tempfile
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent.parent
OUTPUT_JSON = BASE_DIR / "shared" / "offline_seed" / "offline_seed.json"

if str(BASE_DIR) not in sys.path:
    sys.path.insert(0, str(BASE_DIR))

from app import app
from models import Card, Collection, PokemonCard, PokemonSet


def infer_image_path(card):
    """Preserva URLs remotas e normaliza caminhos locais da seed."""
    image_url = (card.image_url or "").strip()
    if not image_url:
        if card.card_number:
            return f"cards/{card.card_number}.png"
        return None

    if image_url.startswith("cards/"):
        return image_url

    if image_url.startswith("/static/cards/"):
        return image_url.replace("/static/", "", 1)

    if image_url.startswith("static/cards/"):
        return image_url.replace("static/", "", 1)

    if image_url.startswith("http://") or image_url.startswith("https://"):
        return image_url

    match = re.search(r"/cards/(\d+)\.(jpg|jpeg|png|webp)$", image_url, flags=re.IGNORECASE)
    if match:
        return image_url

    return image_url or None


def export_seed(pokemon_only=False, allow_personal_overwrite=False):
    with app.app_context():
        collections = Collection.query.order_by(Collection.id).all()
        cards = Card.query.order_by(Card.collection_id, Card.collection_number).all()
        pokemon_sets = PokemonSet.query.order_by(PokemonSet.id).all()
        pokemon_cards = PokemonCard.query.order_by(PokemonCard.set_id, PokemonCard.position, PokemonCard.id).all()

        payload = {
            "collections": [
                {
                    "id": c.id,
                    "name": c.name,
                    "description": c.description,
                    "total_cards": c.total_cards or 0,
                    "serie": c.serie or 1,
                    "folder_name": c.folder_name or "Sem Pasta",
                    "notes": c.notes or "",
                }
                for c in collections
            ],
            "cards": [
                {
                    "id": card.id,
                    "collection_id": card.collection_id,
                    "collection_number": card.collection_number,
                    "name": card.name,
                    "tipoOrigem": card.tipoOrigem or "Konami",
                    "quantity": card.quantity or 0,
                    "language": card.language or "Portugues",
                    "image_path": infer_image_path(card),
                    "rarity": card.rarity,
                    "set_name": card.set_name,
                    "card_number": card.card_number,
                    "card_type": card.card_type,
                    "condition": card.condition,
                    "notes": card.notes,
                    "purchase_price": card.purchase_price,
                    "current_value": card.current_value,
                }
                for card in cards
            ],
            "pokemon_sets": [item.to_dict() for item in pokemon_sets],
            "pokemon_cards": [item.to_dict() for item in pokemon_cards],
        }

    original = json.loads(OUTPUT_JSON.read_text(encoding="utf-8")) if OUTPUT_JSON.exists() else None
    if pokemon_only:
        # Nao substitui dados Yu-Gi-Oh quando o banco de origem e apenas Pokemon.
        if original is None:
            raise ValueError("Seed existente necessaria para --pokemon-only")
        if not isinstance(original.get("collections"), list) or not isinstance(original.get("cards"), list):
            raise ValueError("Seed existente invalida")
        payload = dict(original, pokemon_sets=payload["pokemon_sets"], pokemon_cards=payload["pokemon_cards"])

    if original is not None and not allow_personal_overwrite:
        # Sem metadados de versao nao se sabe se diferencas pessoais sao intencionais.
        for section, fields in (
            ("collections", ("description", "folder_name", "notes")),
            ("cards", ("quantity", "tipoOrigem", "language", "condition", "notes", "purchase_price", "current_value")),
            ("pokemon_cards", ("quantity", "notes", "purchase_price", "current_value")),
        ):
            incoming = {item["id"]: item for item in payload.get(section, [])}
            for old in original.get(section, []):
                new = incoming.get(old["id"])
                if new is None or any(key in old and old[key] != new.get(key) for key in fields):
                    raise ValueError(f"Exportacao recusada: {section} perderia dados locais; "
                                     "revise e use --allow-personal-overwrite explicitamente")
        for section in ("pokemon_sets",):
            if {x["id"] for x in original.get(section, [])} - {x["id"] for x in payload.get(section, [])}:
                raise ValueError(f"Exportacao recusada: {section} perderia registros")

    OUTPUT_JSON.parent.mkdir(parents=True, exist_ok=True)
    contents = json.dumps(payload, ensure_ascii=True, indent=2)
    if original is not None and original != payload:
        backup_dir = OUTPUT_JSON.parent / "backup"
        backup_dir.mkdir(parents=True, exist_ok=True)
        fd, backup = tempfile.mkstemp(prefix="seed_pre_export_", suffix=".json", dir=backup_dir)
        with os.fdopen(fd, "w", encoding="utf-8") as file:
            file.write(OUTPUT_JSON.read_text(encoding="utf-8"))
        print(f"Backup da seed: {backup}")
    fd, temporary = tempfile.mkstemp(prefix=".seed_", suffix=".tmp", dir=OUTPUT_JSON.parent)
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as file:
            file.write(contents)
        os.replace(temporary, OUTPUT_JSON)
    finally:
        if os.path.exists(temporary):
            os.unlink(temporary)

    print("=" * 60)
    print("Seed local exportada com sucesso")
    print(f"Arquivo: {OUTPUT_JSON}")
    print(f"Colecoes: {len(payload['collections'])}")
    print(f"Cartas: {len(payload['cards'])}")
    print("=" * 60)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--pokemon-only", action="store_true",
                        help="atualiza somente Pokemon na seed existente")
    parser.add_argument("--allow-personal-overwrite", action="store_true",
                        help="permite substituir dados pessoais da seed apos revisao")
    args = parser.parse_args()
    export_seed(pokemon_only=args.pokemon_only, allow_personal_overwrite=args.allow_personal_overwrite)
