"""Testes isolados: python -m unittest outros.test_pokemon -v."""
import json
from contextlib import closing
import os
from pathlib import Path
import re
import sqlite3
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT))
TEMP = tempfile.TemporaryDirectory()
os.environ['TCG_DATABASE_URI'] = 'sqlite:///' + (Path(TEMP.name) / 'test.db').as_posix()

from app import app
from models import Card, Collection, PokemonCard, PokemonSet, db
from outros import export_offline_seed, import_pokemon, sync_android_offline_assets


def tearDownModule():
    with app.app_context():
        db.session.remove()
        db.engine.dispose()
    TEMP.cleanup()


def fixture():
    return {'id': 'test-set', 'name': 'Teste', 'releaseDate': '2014-12-31',
            'serie': {'name': 'Serie'}, 'cardCount': {'total': 1},
            'cards': [{'id': 'test-card', 'localId': '001', 'name': 'Carta',
                       'image': 'https://assets.tcgdex.net/test'}]}


class PokemonTests(unittest.TestCase):
    def setUp(self):
        self.client = app.test_client()
        with app.app_context():
            db.drop_all()
            db.create_all()
            group = Collection(name='Yu-Gi-Oh')
            db.session.add(group)
            db.session.flush()
            db.session.add(Card(collection_id=group.id, collection_number=1, name='Carta antiga', quantity=9))
            import_pokemon.save_catalog([fixture()])

    def test_api_persistence_and_separation(self):
        self.assertEqual(len(self.client.get('/api/collections').json), 1)
        self.assertEqual(self.client.get('/api/pokemon/sets?year=2014').json[0]['id'], 'test-set')
        self.assertEqual(self.client.get('/api/pokemon/sets?year=2026').json, [])
        self.assertEqual(self.client.get('/api/pokemon/sets?year=2013').status_code, 400)
        self.assertEqual(self.client.get('/api/pokemon/sets?year=' + '9' * 5000).status_code, 400)
        self.assertEqual(self.client.get('/api/pokemon/sets/absent/cards').status_code, 404)
        self.assertEqual(self.client.get('/api/pokemon/sets/test-set/cards').json[0]['local_id'], '001')
        self.assertEqual(self.client.patch('/api/pokemon/cards/test-card', json={'quantity': 7, 'notes': 'minha'}).status_code, 200)
        summary = self.client.get('/api/pokemon/sets').json[0]
        self.assertEqual((summary['cards_count'], summary['owned_cards']), (1, 1))
        changed = fixture()
        changed['cards'][0]['name'] = 'Novo'
        with app.app_context():
            import_pokemon.save_catalog([changed])
            self.assertEqual(db.session.get(PokemonCard, 'test-card').quantity, 7)
            self.assertEqual(db.session.get(PokemonCard, 'test-card').notes, 'minha')
            self.assertEqual(Card.query.one().quantity, 9)
        self.assertEqual(self.client.get('/api/pokemon/cards/test-card').json['name'], 'Novo')

    def test_invalid_update_is_atomic(self):
        for data in ({}, {'quantity': -1}, {'quantity': True}, {'quantity': 2**31},
                     {'notes': None}, {'quantity': 2, 'notes': 1}, {'id': 'x'}):
            with self.subTest(data=data):
                self.assertEqual(self.client.patch('/api/pokemon/cards/test-card', json=data).status_code, 400)
        self.assertEqual(self.client.patch('/api/pokemon/cards/missing', json={'quantity': 1}).status_code, 404)
        self.assertEqual(self.client.get('/api/pokemon/cards/test-card').json['quantity'], 0)

    def test_export_and_validate_seed(self):
        with tempfile.TemporaryDirectory() as tmp:
            target = Path(tmp) / 'seed.json'
            with patch.object(export_offline_seed, 'OUTPUT_JSON', target):
                export_offline_seed.export_seed()
            payload = sync_android_offline_assets.validate(target)
            self.assertEqual(payload['pokemon_cards'][0]['set_id'], 'test-set')
            self.assertEqual(payload['cards'][0]['quantity'], 9)
            payload['pokemon_cards'][0]['set_id'] = 'missing'
            target.write_text(json.dumps(payload), encoding='utf8')
            with self.assertRaises(ValueError):
                sync_android_offline_assets.validate(target)

    def test_pokemon_only_export_preserves_original_seed(self):
        with tempfile.TemporaryDirectory() as tmp:
            target = Path(tmp) / 'seed.json'
            original = {'collections': [{'id': 42}], 'cards': [{'id': 5, 'collection_id': 42}]}
            target.write_text(json.dumps(original), encoding='utf8')
            with patch.object(export_offline_seed, 'OUTPUT_JSON', target):
                export_offline_seed.export_seed(pokemon_only=True)
            result = sync_android_offline_assets.validate(target)
            self.assertEqual(result['collections'], original['collections'])
            self.assertEqual(result['cards'], original['cards'])
            self.assertEqual(result['pokemon_cards'][0]['id'], 'test-card')

    def test_download_filters_dates_and_preserves_numbers(self):
        before = fixture()
        before['releaseDate'] = '2013-12-31'
        after = fixture()
        after['releaseDate'] = '2026-12-31'
        with patch.object(import_pokemon, 'fetch_json', side_effect=[
                [{'id': 'test-set'}], after]):
            result, missing, digital = import_pokemon.download_catalog(None, delay=0)
        self.assertEqual(result[0]['cards'][0]['localId'], '001')
        self.assertFalse(missing or digital)
        with patch.object(import_pokemon, 'fetch_json', side_effect=[
                [{'id': 'test-set'}], before]):
            self.assertEqual(import_pokemon.download_catalog(None, delay=0)[0], [])

    def test_download_failure_never_commits_partial_data(self):
        with patch.object(import_pokemon, 'fetch_json', side_effect=[
                [{'id': 'test-set'}, {'id': 'bad'}], fixture(), ValueError('bad')]):
            with self.assertRaises(ValueError):
                import_pokemon.download_catalog(None, delay=0)
        with app.app_context():
            self.assertEqual(PokemonSet.query.count(), 1)

    def test_save_rollback_on_collision(self):
        second = fixture()
        second['id'] = 'different-set'
        with app.app_context():
            with self.assertRaises(ValueError):
                import_pokemon.save_catalog([second])
            self.assertIsNone(db.session.get(PokemonSet, 'different-set'))
            self.assertEqual(Card.query.one().quantity, 9)

    def test_startup_adds_tables_to_existing_sqlite(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / 'old.db'
            with closing(sqlite3.connect(path)) as conn:
                with conn:
                    conn.execute('CREATE TABLE collections (id INTEGER PRIMARY KEY, folder_name TEXT)')
                    conn.execute("INSERT INTO collections VALUES (1, 'Preservada')")
            env = os.environ.copy()
            env['TCG_DATABASE_URI'] = 'sqlite:///' + path.as_posix()
            subprocess.run([sys.executable, '-c', 'import app'], cwd=ROOT, env=env, check=True)
            with closing(sqlite3.connect(path)) as conn:
                self.assertEqual(conn.execute('SELECT folder_name FROM collections').fetchone()[0], 'Preservada')
                tables = {r[0] for r in conn.execute("SELECT name FROM sqlite_master WHERE type='table'")}
                self.assertTrue({'pokemon_sets', 'pokemon_cards'}.issubset(tables))

    def test_room_migration_sql_preserves_legacy_rows(self):
        source = (ROOT / 'android-offline/app/src/main/java/com/texupdate/'
                  'tcgcollection/data/TcgDatabase.kt').read_text(encoding='utf8')
        migration = source.split('val MIGRATION_1_2', 1)[1].split('val MIGRATION_2_3', 1)[0]
        statements = re.findall(r'db\.execSQL\("([^"]+)"\)', migration)
        self.assertEqual(len(statements), 3)
        with closing(sqlite3.connect(':memory:')) as conn:
            conn.execute('PRAGMA foreign_keys=ON')
            conn.execute('CREATE TABLE cards (id INTEGER PRIMARY KEY, quantity INTEGER)')
            conn.execute('INSERT INTO cards VALUES (1, 8)')
            for statement in statements:
                conn.execute(statement)
            conn.execute("INSERT INTO pokemon_sets VALUES ('s','set','2026-01-01',NULL,1,NULL)")
            conn.execute("INSERT INTO pokemon_cards VALUES ('c','s','001','card',NULL,0,2,'note')")
            self.assertEqual(conn.execute('SELECT quantity FROM cards').fetchone()[0], 8)
            self.assertEqual(conn.execute('SELECT quantity, notes FROM pokemon_cards').fetchone(), (2, 'note'))
            with self.assertRaises(sqlite3.IntegrityError):
                conn.execute("INSERT INTO pokemon_cards VALUES ('bad','missing','1','x',NULL,0,0,'')")


if __name__ == '__main__':
    unittest.main()
