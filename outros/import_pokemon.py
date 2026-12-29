#!/usr/bin/env python3
"""Importa catalogo publico TCGdex em ingles, sem substituir inventario local."""
import argparse
from collections import Counter
from datetime import date
from pathlib import Path
import sys
import time
from urllib.parse import quote

import requests
from requests.adapters import HTTPAdapter
from urllib3.util.retry import Retry

BASE_DIR = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(BASE_DIR))
BASE_URL = 'https://api.tcgdex.net/v2/en/sets'


def fetch_json(session, url):
    response = session.get(url, timeout=(10, 40))
    response.raise_for_status()
    return response.json()


def download_catalog(session, only_ids=None, delay=0.1):
    """Carrega tudo antes de gravar: uma falha de rede nao produz importacao parcial."""
    listing = fetch_json(session, BASE_URL)
    if not isinstance(listing, list) or not listing:
        raise ValueError('Lista de colecoes invalida ou vazia')
    ids = []
    for entry in listing:
        if not isinstance(entry, dict) or not isinstance(entry.get('id'), str) or not entry['id']:
            raise ValueError('ID de colecao invalido')
        ids.append(entry['id'])
    if len(set(ids)) != len(ids):
        raise ValueError('IDs de colecao duplicados')
    if only_ids:
        missing = set(only_ids) - set(ids)
        if missing:
            raise ValueError('IDs nao encontrados: ' + ', '.join(sorted(missing)))
        ids = [item for item in ids if item in only_ids]
    results, missing_dates, excluded_digital = [], [], []
    for set_id in ids:
        detail = fetch_json(session, BASE_URL + '/' + quote(set_id, safe=''))
        if not isinstance(detail, dict) or detail.get('id') != set_id:
            raise ValueError(f'Colecao invalida: {set_id}')
        raw_date = detail.get('releaseDate')
        try:
            release_date = date.fromisoformat(raw_date)
        except (ValueError, TypeError):
            missing_dates.append(set_id)
            continue
        if not 2014 <= release_date.year <= 2026:
            continue
        detail['releaseDate'] = release_date.isoformat()
        series = detail.get('serie') or {}
        if not isinstance(series, dict):
            raise ValueError(f'Serie invalida: {set_id}')
        if series.get('id') == 'tcgp':
            excluded_digital.append(set_id)
            continue
        cards = detail.get('cards')
        counts = detail.get('cardCount')
        if not isinstance(cards, list) or not isinstance(counts, dict) or type(counts.get('total')) is not int or counts['total'] < 0:
            raise ValueError(f'Cartas/contagem invalidas: {set_id}')
        if not isinstance(detail.get('name'), str) or not detail['name']:
            raise ValueError(f'Nome de colecao invalido: {set_id}')
        seen = set()
        for card in cards:
            if (not isinstance(card, dict) or any(not isinstance(card.get(key), str) or not card[key]
                                                  for key in ('id', 'localId', 'name'))
                    or card['id'] in seen):
                raise ValueError(f'Carta invalida ou duplicada: {set_id}')
            seen.add(card['id'])
        results.append(detail)
        if delay:
            time.sleep(delay)
    card_ids = [card['id'] for detail in results for card in detail['cards']]
    if len(card_ids) != len(set(card_ids)):
        raise ValueError('ID de carta duplicado entre colecoes')
    return results, missing_dates, excluded_digital


def save_catalog(details):
    from models import PokemonCard, PokemonSet, db
    try:
        for detail in details:
            item = db.session.get(PokemonSet, detail['id'])
            if item is None:
                item = PokemonSet(id=detail['id'])
                db.session.add(item)
            item.name = detail['name']
            item.release_date = detail['releaseDate']
            item.series = (detail.get('serie') or {}).get('name')
            item.total_cards = detail['cardCount']['total']
            item.logo_url = detail['logo'] + '.webp' if detail.get('logo') else None
            for position, source in enumerate(detail['cards']):
                card = db.session.get(PokemonCard, source['id'])
                if card is None:
                    card = PokemonCard(id=source['id'], quantity=0, notes='')
                    db.session.add(card)
                elif card.set_id != item.id:
                    raise ValueError(f"ID de carta pertence a outra colecao: {source['id']}")
                card.set_id = item.id
                card.local_id = source['localId']
                card.name = source['name']
                card.position = position
                card.image_url = source['image'] + '/low.webp' if source.get('image') else None
        db.session.commit()
    except Exception:
        db.session.rollback()
        raise


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--set', action='append', dest='sets', help='ID TCGdex; pode repetir')
    parser.add_argument('--dry-run', action='store_true', help='consulta sem escrever no banco')
    args = parser.parse_args()
    session = requests.Session()
    session.mount('https://', HTTPAdapter(max_retries=Retry(
        total=3, backoff_factor=1, status_forcelist=[429, 500, 502, 503, 504])))
    try:
        details, missing, digital = download_catalog(session, args.sets)
        counts = Counter(item['releaseDate'][:4] for item in details)
        for year in range(2014, 2027):
            print(f'{year}: {counts[str(year)]} colecoes')
        incomplete = [item['id'] for item in details if len(item['cards']) != item['cardCount']['total']]
        print(f"Cartas: {sum(len(item['cards']) for item in details)}; "
              f"contagens divergentes: {', '.join(incomplete) or 'nenhuma'}")
        print(f"Sem data valida (ano desconhecido): {', '.join(missing) or 'nenhuma'}")
        print(f"TCG Pocket excluido: {', '.join(digital) or 'nenhuma'}")
        if not args.dry_run:
            from app import app
            with app.app_context():
                save_catalog(details)
            print('Importacao concluida; inventario anterior preservado.')
    except (requests.RequestException, ValueError, TypeError, KeyError) as exc:
        print(f'Importacao abortada: {exc}', file=sys.stderr)
        return 1
    finally:
        session.close()
    return 0


if __name__ == '__main__':
    sys.exit(main())
