import json
from unittest import TestCase, mock
from datetime import datetime
import edgedesk
from loopback import Local


def detail():
    return {
        "ticket": {
            "id": "kite-1048",
            "ticket_no": 1048,
            "priority": "urgent",
            "status": "working",
            "requester": "Personal data excluded",
            "description": "Sensitive free text",
            "created_at": 1800000000,
        },
        "messages": [
            {
                "created_at": 1800000001,
                "role": "agent",
                "body": "Private note excluded",
                "internal": 1,
                "author": "Personal data excluded",
            }
        ],
        "attachments": [{"filename": "Confidential.pdf"}],
    }


class ConnectorTest(TestCase):
    def test_private_fields_are_dropped_by_allowlist(self):
        exported = edgedesk.project("kite", detail())
        self.assertEqual(
            set(exported),
            {"reference", "state", "priority", "openedAt", "activities"},
        )
        self.assertEqual(set(exported["activities"][0]), {"at", "role", "internal"})
        self.assertIs(exported["activities"][0]["internal"], True)
        self.assertNotIn("excluded", json.dumps(exported))
        self.assertNotIn(".pdf", json.dumps(exported))

    def test_expected_ticket_id_and_origin_only(self):
        with self.assertRaises(ValueError):
            edgedesk.project("tide", detail())
        with self.assertRaises(ValueError):
            edgedesk.project("kite", {"ticket": {"ticket_no": 1048, "id": "other"}})
        for invalid in ("https://example.invalid/", "//example.invalid/", "/file#fragment",
                        "http://127.0.0.1:6219/api/identity", "relative"):
            with self.assertRaises(ValueError):
                Local(6412).target(invalid)

    def test_timestamp_is_explicit_utc_with_no_local_zone_assumption(self):
        value = 1800000001
        result = edgedesk.stamp(value)
        self.assertEqual(datetime.fromisoformat(result.replace("Z", "+00:00")).timestamp(), value)
        self.assertEqual(result[-1], "Z")
        with self.assertRaises(ValueError):
            edgedesk.stamp(2.5)

    def test_visibility_must_be_known(self):
        value = detail()
        value["messages"][0]["internal"] = "0"
        with self.assertRaises(ValueError):
            edgedesk.project("kite", value)

    def test_rejects_an_incomplete_snapshot_and_closes_the_session(self):
        with mock.patch.object(Local, "call") as request:
            request.side_effect = [
                {"service": "edgedesk", "local": True},
                {"location": "/api/identity/authorize?test"},
                "/api/auth/callback?test",
                "/",
                {"actor": {"org_id": "kite", "role": "admin", "csrf": "test"}},
                {"tickets": []},
                None,
            ]
            with self.assertRaises(RuntimeError):
                edgedesk.fetch("kite", 6412)
            self.assertEqual(request.call_args.kwargs["method"], "DELETE")

    def test_does_not_follow_a_substituted_authorization_origin(self):
        with mock.patch.object(Local, "call") as request:
            request.side_effect = [
                {"service": "edgedesk", "local": True},
                {"location": "https://example.invalid/api/identity/authorize?test"},
            ]
            with self.assertRaises(ValueError):
                edgedesk.fetch("kite", 6412)
            self.assertEqual(request.call_count, 2)
