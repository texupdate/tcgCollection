"""Testes isolados de valores, merge/exportacao e recuperacao da seed."""
import json
import os
from contextlib import closing
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import sqlite3
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT))
TEMP = tempfile.TemporaryDirectory()
os.environ['TCG_DATABASE_URI'] = 'sqlite:///' + (Path(TEMP.name) / 'tests.db').as_posix()

from app import app
from models import Card, Collection, PokemonCard, PokemonSet, db
from outros import export_offline_seed, restore_yugioh_seed


def tearDownModule():
    with app.app_context():
        db.session.remove()
        db.engine.dispose()
    TEMP.cleanup()


class MoneyTest(unittest.TestCase):
    def setUp(self):
        self.client = app.test_client()
        with app.app_context():
            db.drop_all()
            db.create_all()
            db.session.add(Collection(id=1, name='Teste'))
            db.session.add(PokemonSet(id='s', name='Teste', release_date='2024-01-01'))
            db.session.flush()
            db.session.add(Card(id=1, collection_id=1, collection_number=1, name='A', quantity=3))
            db.session.add(Card(id=2, collection_id=1, collection_number=2, name='B', quantity=4))
            db.session.add(PokemonCard(id='p', set_id='s', local_id='1', name='P',
                                       position=1, quantity=2, notes='nota'))
            db.session.commit()

    def test_partial_updates_totals_and_null(self):
        self.assertEqual(self.client.put('/api/cards/1', json={
            'current_value': '1,005', 'purchase_price': 2.345}).status_code, 200)
        self.assertEqual(self.client.patch('/api/pokemon/cards/p', json={
            'current_value': '4.125', 'purchase_price': 0}).status_code, 200)
        self.assertEqual(self.client.put('/api/cards/1', json={'quantity': 2}).json['purchase_price'], 2.35)
        self.assertEqual(self.client.patch('/api/pokemon/cards/p', json={'notes': 'nova'}).json['current_value'], 4.13)
        for endpoint in ('/api/collections', '/api/collections/1'):
            data = self.client.get(endpoint).json
            data = data[0] if isinstance(data, list) else data
            self.assertEqual((data['total_value_exact'], data['unpriced_quantity']), ('2.02', 4))
        self.assertEqual(self.client.get('/api/stats').json['total_value_exact'], '2.02')
        pokemon = self.client.get('/api/pokemon/sets').json[0]
        self.assertEqual((pokemon['total_value_exact'], pokemon['unpriced_quantity']), ('8.26', 0))
        self.assertEqual(self.client.get('/api/pokemon/stats').json['total_value_exact'], '8.26')
        self.assertIsNone(self.client.patch('/api/pokemon/cards/p', json={'current_value': None}).json['current_value'])
        self.assertEqual(self.client.get('/api/pokemon/stats').json['unpriced_quantity'], 2)

    def test_invalid_is_atomic(self):
        bad = [-1, True, 'NaN', 'Infinity', '', '1_2', '1e999999999', '1e-999999999', 1000000000, {}, []]
        for price in bad:
            for url, method in (('/api/cards/1', self.client.put), ('/api/pokemon/cards/p', self.client.patch)):
                with self.subTest(price=price, url=url):
                    self.assertEqual(method(url, json={'quantity': 9, 'current_value': price}).status_code, 400)
        for quantity in (-1, True, 2.5, 2**31, None):
            self.assertEqual(self.client.put('/api/cards/1', json={'quantity': quantity}).status_code, 400)
            self.assertEqual(self.client.patch('/api/pokemon/cards/p', json={'quantity': quantity}).status_code, 400)
        self.assertEqual(self.client.get('/api/cards/1').json['quantity'], 3)
        self.assertEqual(self.client.get('/api/pokemon/cards/p').json['quantity'], 2)

    def test_concurrent_atomic_deltas_and_boundaries(self):
        def increment(url):
            with app.test_client() as client:
                response = client.post(url)
                self.assertEqual(response.status_code, 200)

        for url, card_url, initial in (
                ('/api/cards/1/increment', '/api/cards/1', 3),
                ('/api/pokemon/cards/p/increment', '/api/pokemon/cards/p', 2)):
            with self.subTest(url=url), ThreadPoolExecutor(max_workers=8) as pool:
                list(pool.map(increment, [url] * 80))
            self.assertEqual(self.client.get(card_url).json['quantity'], initial + 80)
            for _ in range(initial + 82):
                result = self.client.post(card_url + '/decrement')
                self.assertEqual(result.status_code, 200)
            self.assertEqual(self.client.get(card_url).json['quantity'], 0)
            self.assertEqual(self.client.post(card_url + '/decrement').json['quantity'], 0)
            self.assertEqual(self.client.post(card_url + '/increment').json['quantity'], 1)
            method = self.client.patch if '/pokemon/' in card_url else self.client.put
            self.assertEqual(method(card_url, json={'quantity': 2147483647}).status_code, 200)
            self.assertEqual(self.client.post(card_url + '/increment').status_code, 400)
            self.assertEqual(self.client.get(card_url).json['quantity'], 2147483647)
        self.assertEqual(self.client.post('/api/cards/99999/increment').status_code, 404)
        self.assertEqual(self.client.post('/api/pokemon/cards/missing/decrement').status_code, 404)

    def test_seed_export_blocks_data_loss_and_backs_up_override(self):
        with tempfile.TemporaryDirectory() as tmp:
            target = Path(tmp) / 'seed.json'
            old = {'collections': [{'id': 42}], 'cards': [{'id': 42, 'quantity': 8}],
                   'pokemon_sets': [], 'pokemon_cards': []}
            target.write_text(json.dumps(old), encoding='utf8')
            with patch.object(export_offline_seed, 'OUTPUT_JSON', target):
                with self.assertRaises(ValueError):
                    export_offline_seed.export_seed()
                self.assertEqual(json.loads(target.read_text()), old)
                export_offline_seed.export_seed(allow_personal_overwrite=True)
            backup = list((target.parent / 'backup').glob('*.json'))
            self.assertEqual(len(backup), 1)
            self.assertEqual(json.loads(backup[0].read_text()), old)

    def test_recover_real_seed_on_copy_preserves_pokemon(self):
        source = ROOT / 'instance/tcg_collection.db'
        seed = ROOT / 'shared/offline_seed/offline_seed.json'
        if not source.exists() or not seed.exists():
            self.skipTest('Artefatos locais indisponiveis')
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / 'copy.db'
            with closing(sqlite3.connect(source.resolve().as_uri() + '?mode=ro', uri=True)) as db_source:
                with closing(sqlite3.connect(path)) as target:
                    db_source.backup(target)
            with closing(sqlite3.connect(path)) as conn:
                if conn.execute('select count(*) from collections').fetchone()[0] or conn.execute('select count(*) from cards').fetchone()[0]:
                    self.skipTest('Banco Yu-Gi-Oh nao vazio: nao testar importacao')
                before_column_count = len(list(conn.execute('pragma table_info(pokemon_cards)')))
                before = list(conn.execute('select * from pokemon_cards order by id'))
            env = dict(os.environ, TCG_DATABASE_URI='sqlite:///' + path.as_posix())
            subprocess.run([sys.executable, '-c',
                            "from app import app; assert app.test_client().get('/api/collections').json == []"],
                           cwd=ROOT, env=env, check=True)
            # A inicializacao anterior migrou apenas a copia; compare o inventario
            # completo apos a migracao, antes de recuperar Yu-Gi-Oh.
            with closing(sqlite3.connect(path)) as conn:
                after_migration = list(conn.execute('select * from pokemon_cards order by id'))
            self.assertEqual(before, [row[:before_column_count] for row in after_migration])
            restore_yugioh_seed.restore(path, seed)
            restore_yugioh_seed.restore(path, seed, apply=True)
            payload = json.loads(seed.read_text(encoding='utf8'))
            with closing(sqlite3.connect(path)) as conn:
                self.assertEqual(conn.execute('select count(*) from collections').fetchone()[0], len(payload['collections']))
                self.assertEqual(conn.execute('select count(*) from cards').fetchone()[0], len(payload['cards']))
                self.assertEqual(after_migration, list(conn.execute('select * from pokemon_cards order by id')))
                self.assertEqual(conn.execute('select count(*) from cards where created_at is not null').fetchone()[0], 0)
            self.assertEqual(len(list(Path(tmp).glob('tcg_pre_restore_*.db'))), 1)
            with self.assertRaises(ValueError):
                restore_yugioh_seed.restore(path, seed, apply=True)
            command = ("from app import app; c=app.test_client(); "
                       f"assert len(c.get('/api/collections').json)=={len(payload['collections'])}; "
                       "assert sum(len(c.get('/api/collections/%s/cards'%x['id']).json) "
                       f"for x in c.get('/api/collections').json)=={len(payload['cards'])}")
            subprocess.run([sys.executable, '-c', command], cwd=ROOT, env=env, check=True)

    def test_existing_sqlite_migrates_with_backup(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / 'old.db'
            with closing(sqlite3.connect(path)) as conn:
                conn.execute('CREATE TABLE pokemon_cards (id TEXT PRIMARY KEY, quantity INTEGER, notes TEXT)')
                conn.execute("INSERT INTO pokemon_cards VALUES ('x',7,'local')")
                conn.commit()
            env = dict(os.environ, TCG_DATABASE_URI='sqlite:///' + path.as_posix())
            subprocess.run([sys.executable, '-c', 'import app'], cwd=ROOT, env=env, check=True)
            backups = list(Path(tmp).glob('tcg_pre_money_*.db'))
            self.assertEqual(len(backups), 1)
            with closing(sqlite3.connect(path)) as conn, closing(sqlite3.connect(backups[0])) as backup:
                self.assertEqual(conn.execute('SELECT quantity,notes,purchase_price,current_value FROM pokemon_cards').fetchone(),
                                 (7, 'local', None, None))
                self.assertEqual(backup.execute('SELECT quantity,notes FROM pokemon_cards').fetchone(), (7, 'local'))

    def test_isolated_restore_verifies_backup_and_preserves_other_tables(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / 'copy.db'
            seed = Path(tmp) / 'seed.json'
            with app.app_context():
                source_path = db.engine.url.database
            with closing(sqlite3.connect(source_path)) as source, closing(sqlite3.connect(path)) as target:
                source.backup(target)
                target.execute('DELETE FROM cards')
                target.execute('DELETE FROM collections')
                target.commit()
                before = list(target.execute('SELECT * FROM pokemon_cards'))
            seed.write_text(json.dumps({
                'collections': [{'id': 42, 'name': 'Teste', 'total_cards': 1}],
                'cards': [{'id': 50, 'collection_id': 42, 'collection_number': 1,
                           'name': 'Carta', 'quantity': 2, 'purchase_price': 3.25,
                           'current_value': 4.5}]
            }), encoding='utf8')
            restore_yugioh_seed.restore(path, seed, apply=True)
            backups = list(Path(tmp).glob('tcg_pre_restore_*.db'))
            self.assertEqual(len(backups), 1)
            with closing(sqlite3.connect(path)) as conn, closing(sqlite3.connect(backups[0])) as backup:
                self.assertEqual(conn.execute('PRAGMA integrity_check').fetchall(), [('ok',)])
                self.assertEqual(backup.execute('PRAGMA integrity_check').fetchall(), [('ok',)])
                self.assertEqual(list(conn.execute('SELECT * FROM pokemon_cards')), before)
                self.assertEqual(backup.execute('SELECT COUNT(*) FROM collections').fetchone()[0], 0)
                self.assertEqual(conn.execute('SELECT quantity,purchase_price,current_value,created_at FROM cards').fetchone(),
                                 (2, 3.25, 4.5, None))
            with self.assertRaises(ValueError):
                restore_yugioh_seed.restore(path, seed, apply=True)

    def test_restore_refuses_active_reader_without_changes(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / 'copy.db'
            seed = Path(tmp) / 'seed.json'
            with app.app_context():
                source_path = db.engine.url.database
            with closing(sqlite3.connect(source_path)) as source, closing(sqlite3.connect(path)) as target:
                source.backup(target)
                target.execute('DELETE FROM cards')
                target.execute('DELETE FROM collections')
                target.commit()
            seed.write_text(json.dumps({
                'collections': [{'id': 42, 'name': 'Teste'}],
                'cards': [{'id': 50, 'collection_id': 42, 'collection_number': 1, 'name': 'Carta'}]
            }), encoding='utf8')
            with self.assertRaises(ValueError):
                restore_yugioh_seed.restore(path, seed, require_versioned_yugioh=True)
            with closing(sqlite3.connect(path)) as reader:
                reader.execute('BEGIN')
                reader.execute('SELECT COUNT(*) FROM collections').fetchone()
                with self.assertRaises(sqlite3.OperationalError):
                    restore_yugioh_seed.restore(path, seed, apply=True)
                reader.rollback()
                self.assertEqual(reader.execute('SELECT COUNT(*) FROM collections').fetchone()[0], 0)
            with patch.object(restore_yugioh_seed, 'other_tables_digest', side_effect=[b'before', b'after']):
                with self.assertRaises(ValueError):
                    restore_yugioh_seed.restore(path, seed, apply=True)
            with closing(sqlite3.connect(path)) as conn:
                self.assertEqual(conn.execute('SELECT COUNT(*) FROM collections').fetchone()[0], 0)
                self.assertEqual(conn.execute('SELECT COUNT(*) FROM cards').fetchone()[0], 0)


if __name__ == '__main__':
    unittest.main()
