#!/usr/bin/env python3
"""Recupera Yu-Gi-Oh da seed somente quando ambas as tabelas estiverem vazias.

Por padrao apenas verifica; --apply cria backup SQLite e importa em transacao.
Datas ausentes da seed permanecem NULL: nao e uma restauracao do historico.
"""
import argparse
from contextlib import closing
import hashlib
import json
import os
from pathlib import Path
import sqlite3
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parent.parent


def assert_no_external_users(database):
    """No Windows, recusa handles abertos por outros processos, mesmo ociosos."""
    if os.name != 'nt':
        return
    import ctypes as c
    import ctypes.wintypes as w

    class Unique(c.Structure):
        _fields_ = [('pid', w.DWORD), ('started', w.FILETIME)]

    class Info(c.Structure):
        _fields_ = [('process', Unique), ('name', w.WCHAR * 256), ('service', w.WCHAR * 64),
                    ('kind', c.c_int), ('status', w.ULONG), ('session', w.DWORD),
                    ('restartable', w.BOOL)]

    manager = c.WinDLL('rstrtmgr')
    manager.RmStartSession.argtypes = [c.POINTER(w.DWORD), w.DWORD, w.LPWSTR]
    manager.RmRegisterResources.argtypes = [w.DWORD, w.UINT, c.POINTER(w.LPCWSTR), w.UINT,
                                             c.c_void_p, w.UINT, c.c_void_p]
    manager.RmGetList.argtypes = [w.DWORD, c.POINTER(w.UINT), c.POINTER(w.UINT),
                                  c.POINTER(Info), c.POINTER(w.DWORD)]
    manager.RmEndSession.argtypes = [w.DWORD]
    paths = [database] + [Path(str(database) + suffix) for suffix in ('-wal', '-shm', '-journal')]
    paths = [str(path) for path in paths if path.exists()]
    handle, token = w.DWORD(), c.create_unicode_buffer(33)
    code = manager.RmStartSession(c.byref(handle), 0, token)
    if code:
        raise OSError(f'Falha ao iniciar verificacao de processos: {code}')
    try:
        resources = (w.LPCWSTR * len(paths))(*paths)
        code = manager.RmRegisterResources(handle, len(paths), resources, 0, None, 0, None)
        if code:
            raise OSError(f'Falha ao verificar arquivos abertos: {code}')
        needed, count, reason = w.UINT(), w.UINT(), w.DWORD()
        code = manager.RmGetList(handle, c.byref(needed), c.byref(count), None, c.byref(reason))
        if code == 0:
            return
        if code != 234:
            raise OSError(f'Falha ao consultar processos: {code}')
        items = (Info * needed.value)()
        count.value = needed.value
        code = manager.RmGetList(handle, c.byref(needed), c.byref(count), items, c.byref(reason))
        if code:
            raise OSError(f'Falha ao consultar processos: {code}')
        if any(items[i].process.pid != os.getpid() for i in range(count.value)):
            raise RuntimeError('Banco ou arquivo auxiliar aberto por outro processo; importacao recusada')
    finally:
        manager.RmEndSession(handle)


def dump_digest(connection):
    """Compara conteudo inteiro sem imprimir dados pessoais."""
    digest = hashlib.sha256()
    for line in connection.iterdump():
        digest.update(line.encode('utf8'))
        digest.update(b'\n')
    return digest.digest()


def other_tables_digest(connection):
    tables = [row[0] for row in connection.execute(
        "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' "
        "AND name NOT IN ('collections','cards') ORDER BY name")]
    digest = hashlib.sha256()
    for table in tables:
        digest.update(table.encode('utf8'))
        escaped = table.replace('"', '""')
        # Ordenar hashes de linhas preserva duplicatas sem depender da ordem fisica.
        rows = [hashlib.sha256(repr(row).encode('utf8')).digest()
                for row in connection.execute(f'SELECT * FROM "{escaped}"')]
        for item in sorted(rows):
            digest.update(item)
    return digest.digest()


def backup_progress(status, remaining, total):
    # Constantes ausentes no sqlite3 do Python 3.10; codigos primarios SQLite 5 e 6.
    if status & 0xff in (5, 6):
        raise RuntimeError('Banco ocupado durante backup; importacao recusada')


def restore(database, seed, apply=False, require_versioned_yugioh=False,
            expected_collections=None, expected_cards=None):
    database = Path(database).resolve()
    payload = json.loads(Path(seed).read_text(encoding='utf8'))
    collections, cards = payload['collections'], payload['cards']
    if expected_collections is not None and len(collections) != expected_collections:
        raise ValueError('Contagem de colecoes diferente da esperada')
    if expected_cards is not None and len(cards) != expected_cards:
        raise ValueError('Contagem de cartas diferente da esperada')
    if require_versioned_yugioh:
        result = subprocess.run(
            ['git', '-C', str(ROOT), 'show', 'HEAD:shared/offline_seed/offline_seed.json'],
            check=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
        versioned = json.loads(result.stdout)
        if any(versioned.get(key) != payload.get(key) for key in ('collections', 'cards')):
            raise ValueError('Dados Yu-Gi-Oh da seed diferem da versao Git HEAD')
    if not collections or not cards:
        raise ValueError('Seed sem colecoes ou cartas')
    ids = {x['id'] for x in collections}
    if (len(ids) != len(collections)
            or len({x['name'] for x in collections}) != len(collections)
            or len({x['id'] for x in cards}) != len(cards)
            or len({(x['collection_id'], x['collection_number']) for x in cards}) != len(cards)
            or any(x['collection_id'] not in ids for x in cards)):
        raise ValueError('Seed contem IDs duplicados, nomes duplicados ou cartas orfas')
    if not database.is_file():
        raise ValueError('Banco nao existe')
    if apply:
        assert_no_external_users(database)
    uri = database.as_uri() + ('?mode=rw' if apply else '?mode=ro')
    with closing(sqlite3.connect(uri, uri=True, timeout=0)) as conn:
        conn.execute('PRAGMA foreign_keys=ON')
        counts = tuple(conn.execute(f'SELECT COUNT(*) FROM {table}').fetchone()[0]
                       for table in ('collections', 'cards'))
        if counts != (0, 0):
            raise ValueError('Importacao recusada: tabelas Yu-Gi-Oh nao estao ambas vazias')
        print(f"Seed: {len(collections)} colecoes, {len(cards)} cartas; banco Yu-Gi-Oh vazio.")
        if not apply:
            print('Simulacao: nenhuma alteracao feita.')
            return
        if conn.execute('PRAGMA journal_mode').fetchone()[0].lower() != 'delete':
            raise ValueError('Modo SQLite diferente de DELETE; revisao manual necessaria')
        if conn.execute('PRAGMA integrity_check').fetchall() != [('ok',)]:
            raise ValueError('Banco de origem falhou em integrity_check')
        if conn.execute('PRAGMA foreign_key_check').fetchone():
            raise ValueError('Banco de origem possui chaves estrangeiras invalidas')
        fd, backup = tempfile.mkstemp(prefix='tcg_pre_restore_', suffix='.db', dir=database.parent)
        os.close(fd)
        try:
            with closing(sqlite3.connect(backup)) as target:
                conn.backup(target, pages=128, progress=backup_progress)
                if target.execute('PRAGMA integrity_check').fetchall() != [('ok',)]:
                    raise ValueError('Backup falhou em integrity_check')
                if target.execute('PRAGMA foreign_key_check').fetchone():
                    raise ValueError('Backup possui chaves estrangeiras invalidas')
        except Exception:
            os.unlink(backup)
            raise
        print(f'Backup SQLite verificado: {backup}')

        # DELETE journal + BEGIN EXCLUSIVE bloqueia leitores e escritores durante o merge.
        conn.execute('PRAGMA locking_mode=EXCLUSIVE')
        conn.execute('BEGIN EXCLUSIVE')
        assert_no_external_users(database)
        with closing(sqlite3.connect(Path(backup).as_uri() + '?mode=ro', uri=True)) as snapshot:
            if dump_digest(conn) != dump_digest(snapshot):
                raise RuntimeError('Banco mudou apos o backup; importacao recusada')
            preserved = other_tables_digest(snapshot)
        counts = tuple(conn.execute(f'SELECT COUNT(*) FROM {table}').fetchone()[0]
                       for table in ('collections', 'cards'))
        if counts != (0, 0):
            raise ValueError('Banco Yu-Gi-Oh deixou de estar vazio; importacao recusada')
        conn.executemany(
            'INSERT INTO collections (id,name,description,total_cards,serie,folder_name,notes,created_at) '
            'VALUES (:id,:name,:description,:total_cards,:serie,:folder_name,:notes,NULL)',
            [dict(id=c['id'], name=c['name'], description=c.get('description'),
                  total_cards=c.get('total_cards', 0), serie=c.get('serie', 1),
                  folder_name=c.get('folder_name', 'Sem Pasta'), notes=c.get('notes', ''))
             for c in collections])
        rows = []
        for card in cards:
            image = card.get('image_path')
            if image and image.startswith('cards/'):
                image = '/static/' + image
            rows.append(dict(id=card['id'], collection_id=card['collection_id'],
                collection_number=card['collection_number'], name=card['name'],
                set_name=card.get('set_name'), card_number=card.get('card_number'),
                rarity=card.get('rarity'), card_type=card.get('card_type'),
                tipoOrigem=card.get('tipoOrigem', 'Konami'), quantity=card.get('quantity', 0),
                condition=card.get('condition'), language=card.get('language'),
                notes=card.get('notes'), image_url=image, purchase_price=card.get('purchase_price'),
                current_value=card.get('current_value')))
        conn.executemany(
            'INSERT INTO cards (id,collection_id,collection_number,name,set_name,card_number,rarity,'
            'card_type,tipoOrigem,quantity,condition,language,notes,image_url,purchase_price,current_value,created_at,updated_at) '
            'VALUES (:id,:collection_id,:collection_number,:name,:set_name,:card_number,:rarity,'
            ':card_type,:tipoOrigem,:quantity,:condition,:language,:notes,:image_url,:purchase_price,:current_value,NULL,NULL)',
            rows)
        if (conn.execute('PRAGMA foreign_key_check').fetchone()
                or conn.execute('PRAGMA integrity_check').fetchall() != [('ok',)]):
            raise ValueError('Integridade referencial invalida; importacao revertida')
        if other_tables_digest(conn) != preserved:
            raise ValueError('Tabelas preexistentes divergiram; importacao revertida')
        after = tuple(conn.execute(f'SELECT COUNT(*) FROM {table}').fetchone()[0]
                      for table in ('collections', 'cards'))
        if after != (len(collections), len(cards)):
            raise ValueError('Contagens divergentes; importacao revertida')
        conn.commit()
        print('Importacao concluida; historico temporal nao consta da seed.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--database', type=Path, default=ROOT / 'instance/tcg_collection.db')
    parser.add_argument('--seed', type=Path, default=ROOT / 'shared/offline_seed/offline_seed.json')
    parser.add_argument('--apply', action='store_true', help='cria backup e aplica a importacao')
    parser.add_argument('--require-versioned-yugioh', action='store_true',
                        help='recusa seed com dados Yu-Gi-Oh diferentes de HEAD')
    parser.add_argument('--expect-collections', type=int, help='exige esta contagem de colecoes')
    parser.add_argument('--expect-cards', type=int, help='exige esta contagem de cartas')
    args = parser.parse_args()
    restore(args.database, args.seed, args.apply, args.require_versioned_yugioh,
            args.expect_collections, args.expect_cards)
