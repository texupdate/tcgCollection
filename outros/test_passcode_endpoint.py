"""Testes do endpoint PATCH /api/cards/<id>/passcode (banco SQLite temporario).

Uso (a partir da raiz do projeto):
    python -m unittest outros.test_passcode_endpoint -v
    python outros/test_passcode_endpoint.py
"""

import os
import sys
import tempfile
import unittest
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent.parent
if str(BASE_DIR) not in sys.path:
    sys.path.insert(0, str(BASE_DIR))

_tmp_dir = tempfile.mkdtemp(prefix="tcg_test_")
_db_path = Path(_tmp_dir) / "test.db"
os.environ["TCG_DATABASE_URI"] = "sqlite:///" + _db_path.as_posix()

import app as app_module  # noqa: E402
from models import Card, Collection, db  # noqa: E402

IMG = "https://images.ygoprodeck.com/images/cards/{}.jpg"


class PasscodeEndpointTest(unittest.TestCase):
    def setUp(self):
        self.app = app_module.app
        self.client = self.app.test_client()
        with self.app.app_context():
            db.drop_all()
            db.create_all()
            c1 = Collection(name="C1")
            c2 = Collection(name="C2")
            db.session.add_all([c1, c2])
            db.session.flush()
            a = Card(collection_id=c1.id, collection_number=1, name="A",
                     card_number="111", image_url=IMG.format(111))
            b = Card(collection_id=c1.id, collection_number=2, name="B",
                     card_number="222", image_url=IMG.format(222))
            other = Card(collection_id=c2.id, collection_number=1, name="Other",
                         card_number="333", image_url=IMG.format(333))
            db.session.add_all([a, b, other])
            db.session.commit()
            self.a, self.b, self.other = a.id, b.id, other.id

    def patch(self, card_id, payload):
        return self.client.patch(f"/api/cards/{card_id}/passcode", json=payload)

    def test_success_updates_passcode_and_image(self):
        r = self.patch(self.a, {"passcode": 46986414})
        self.assertEqual(r.status_code, 200)
        body = r.get_json()
        self.assertEqual(body["card_number"], "46986414")
        self.assertEqual(body["image_url"], IMG.format(46986414))
        self.assertEqual(body["previous_passcode"], "111")
        self.assertTrue(body["image_url_changed"])
        self.assertEqual(r.headers.get("Cache-Control"), "no-store")
        with self.app.app_context():
            self.assertEqual(db.session.get(Card, self.a).image_url, IMG.format(46986414))

    def test_string_and_leading_zeros_normalized(self):
        r = self.patch(self.a, {"passcode": " 00123 "})
        self.assertEqual(r.status_code, 200)
        self.assertEqual(r.get_json()["card_number"], "123")

    def test_same_passcode_is_idempotent(self):
        r = self.patch(self.a, {"passcode": "111"})
        self.assertEqual(r.status_code, 200)
        self.assertFalse(r.get_json()["image_url_changed"])

    def test_same_passcode_in_other_collection_allowed(self):
        r = self.patch(self.a, {"passcode": 333})
        self.assertEqual(r.status_code, 200)

    def test_duplicate_in_same_collection_conflict(self):
        r = self.patch(self.a, {"passcode": 222})
        self.assertEqual(r.status_code, 409)
        self.assertEqual(r.get_json()["conflict"]["id"], self.b)
        with self.app.app_context():
            self.assertEqual(db.session.get(Card, self.a).card_number, "111")

    def test_invalid_values(self):
        for bad in [None, "", "abc", "12a", 1.5, True, [], {}, 0, "0", -5, "-5", "12345678901"]:
            with self.subTest(bad=bad):
                r = self.patch(self.a, {"passcode": bad})
                self.assertEqual(r.status_code, 400, r.get_json())
                self.assertIn("message", r.get_json())

    def test_missing_field_and_bad_payload(self):
        self.assertEqual(self.patch(self.a, {}).status_code, 400)
        r = self.client.patch(f"/api/cards/{self.a}/passcode", data="nope",
                              content_type="application/json")
        self.assertEqual(r.status_code, 400)
        r = self.client.patch(f"/api/cards/{self.a}/passcode", json=[1])
        self.assertEqual(r.status_code, 400)

    def test_card_not_found(self):
        r = self.patch(99999, {"passcode": 123})
        self.assertEqual(r.status_code, 404)
        self.assertIn("message", r.get_json())


if __name__ == "__main__":
    unittest.main()
