#!/usr/bin/env python3
"""
Exporta dados do banco Flask para seed offline do app Android.

Uso:
    python outros/export_offline_seed.py
"""

import json
import re
import sys
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent.parent
OUTPUT_JSON = BASE_DIR / "shared" / "offline_seed" / "offline_seed.json"

if str(BASE_DIR) not in sys.path:
    sys.path.insert(0, str(BASE_DIR))

from app import app
from models import Card, Collection


def infer_image_path(card):
    """Converte image_url atual para caminho relativo offline quando possivel."""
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

    # URL do YGOPRODeck: tenta apontar para arquivo local por pass code.
    match = re.search(r"/cards/(\d+)\.(jpg|jpeg|png|webp)$", image_url, flags=re.IGNORECASE)
    if match:
        return f"cards/{match.group(1)}.png"

    # URLs remotas nao sao copiadas automaticamente.
    if card.card_number:
        return f"cards/{card.card_number}.png"
    return None


def export_seed():
    with app.app_context():
        collections = Collection.query.order_by(Collection.id).all()
        cards = Card.query.order_by(Card.collection_id, Card.collection_number).all()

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
        }

    OUTPUT_JSON.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT_JSON.write_text(json.dumps(payload, ensure_ascii=True, indent=2), encoding="utf-8")

    print("=" * 60)
    print("Seed offline exportada com sucesso")
    print(f"Arquivo: {OUTPUT_JSON}")
    print(f"Colecoes: {len(payload['collections'])}")
    print(f"Cartas: {len(payload['cards'])}")
    print("=" * 60)


if __name__ == "__main__":
    export_seed()
