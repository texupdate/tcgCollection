"""Testes do endpoint PATCH /api/cards/<id>/name (banco SQLite temporario).

Uso (a partir da raiz do projeto):
    python -m unittest outros.test_name_endpoint -v
"""

import os
import sys
import tempfile
import time
import unittest
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent.parent
if str(BASE_DIR) not in sys.path:
    sys.path.insert(0, str(BASE_DIR))

_tmp_dir = tempfile.mkdtemp(prefix="tcg_test_name_")
_db_path = Path(_tmp_dir) / "test.db"
os.environ["TCG_DATABASE_URI"] = "sqlite:///" + _db_path.as_posix()

import app as app_module  # noqa: E402
from models import Card, Collection, db  # noqa: E402


class NameEndpointTest(unittest.TestCase):
    def setUp(self):
        self.app = app_module.app
        self.client = self.app.test_client()
        with self.app.app_context():
            db.drop_all()
            db.create_all()
            c1 = Collection(name="C1")
            db.session.add(c1)
            db.session.flush()
            a = Card(collection_id=c1.id, collection_number=1, name="Old Name",
                     card_number="111", quantity=2)
            db.session.add(a)
            db.session.commit()
            self.a = a.id

    def patch(self, card_id, payload):
        return self.client.patch(f"/api/cards/{card_id}/name", json=payload)

    def test_success_trims_and_updates_timestamp(self):
        with self.app.app_context():
            before = db.session.get(Card, self.a).updated_at
        time.sleep(0.01)
        r = self.patch(self.a, {"name": "  Dark Magician's  "})
        self.assertEqual(r.status_code, 200)
        body = r.get_json()
        self.assertEqual(body["name"], "Dark Magician's")
        self.assertEqual(body["previous_name"], "Old Name")
        self.assertTrue(body["name_changed"])
        self.assertEqual(body["quantity"], 2)
        self.assertEqual(body["card_number"], "111")
        self.assertEqual(r.headers.get("Cache-Control"), "no-store")
        with self.app.app_context():
            card = db.session.get(Card, self.a)
            self.assertEqual(card.name, "Dark Magician's")
            self.assertGreater(card.updated_at, before)

    def test_same_name_is_idempotent(self):
        r = self.patch(self.a, {"name": "Old Name"})
        self.assertEqual(r.status_code, 200)
        self.assertFalse(r.get_json()["name_changed"])

    def test_invalid_values(self):
        for bad in [None, "", "   ", "\t\n", 123, True, [], {}, "x" * 201]:
            with self.subTest(bad=bad):
                r = self.patch(self.a, {"name": bad})
                self.assertEqual(r.status_code, 400, r.get_json())
                self.assertIn("message", r.get_json())
        with self.app.app_context():
            self.assertEqual(db.session.get(Card, self.a).name, "Old Name")

    def test_max_length_accepted(self):
        r = self.patch(self.a, {"name": "x" * 200})
        self.assertEqual(r.status_code, 200)

    def test_missing_field_and_bad_payload(self):
        self.assertEqual(self.patch(self.a, {}).status_code, 400)
        r = self.client.patch(f"/api/cards/{self.a}/name", data="nope",
                              content_type="application/json")
        self.assertEqual(r.status_code, 400)
        r = self.client.patch(f"/api/cards/{self.a}/name", json=[1])
        self.assertEqual(r.status_code, 400)

    def test_card_not_found(self):
        r = self.patch(99999, {"name": "X"})
        self.assertEqual(r.status_code, 404)
        self.assertIn("message", r.get_json())


if __name__ == "__main__":
    unittest.main()
