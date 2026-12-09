import base64
import hashlib
import http.client
import threading
import time
import unittest
from contextlib import closing

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

import server


def b64(raw):
    return base64.urlsafe_b64encode(raw).decode().rstrip("=")


def sign(key, kind, now, body="", parent="", recipient="", outward="1", expires=None):
    public = key.public_key().public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)
    fields = [kind, str(now), str(expires or now + 60000), b64(public), recipient,
              parent, outward, "", b64(body.encode())]
    record_id = hashlib.sha256(".".join(fields).encode()).hexdigest()[:32]
    signed = ".".join(["S1", kind, record_id] + fields[1:]).encode()
    signature = b64(key.sign(signed, ec.ECDSA(hashes.SHA256()))).encode()
    return signed + b"." + signature


class MailboxHttpTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.host = server.create_server(port=0)
        cls.worker = threading.Thread(target=cls.host.serve_forever, daemon=True)
        cls.worker.start()

    @classmethod
    def tearDownClass(cls):
        cls.host.shutdown()
        cls.worker.join()
        cls.host.server_close()

    def setUp(self):
        self.host.mailbox = server.Mailbox()
        self.now = int(time.time() * 1000)
        self.key = ec.generate_private_key(ec.SECP256R1())

    def request(self, method, path, wire=None, headers=None):
        h = {"Content-Type": server.MEDIA}
        h.update(headers or {})
        with closing(http.client.HTTPConnection("127.0.0.1", self.host.server_port, timeout=3)) as conn:
            conn.request(method, path, wire, headers=h)
            response = conn.getresponse()
            return response.status, response.read()

    def put(self, wire):
        return self.request("POST", "/v1/records", wire)[0]

    def test_origin_consent_signatures_expiry_and_dedup(self):
        signed = sign(self.key, "OFFER", self.now, "water")
        self.assertEqual(201, self.put(signed))
        self.assertEqual(200, self.put(sign(self.key, "OFFER", self.now, "water")))
        self.assertEqual(422, self.put(signed.replace(b"OFFER", b"REPLY")))
        self.assertEqual(422, self.put(signed.rsplit(b".", 1)[0] + b".AA"))
        self.assertEqual(422, self.put(sign(self.key, "OFFER", self.now, "water", outward="0")))
        self.assertEqual(422, self.put(sign(self.key, "OFFER", self.now - 120000, "stale")))
        self.assertEqual((200, signed), self.request("GET", "/v1/reports"))
        self.assertEqual((200, b""), self.request("GET", "/v1/notices"))

    def test_notice_changes_require_parent_but_phone_decides_role(self):
        notice = sign(self.key, "CENTRE", self.now, "Drill shelter")
        parent = notice.split(b".")[2].decode()
        correction = sign(self.key, "CORRECTION", self.now, "Closed", parent=parent)
        other = sign(ec.generate_private_key(ec.SECP256R1()), "WITHDRAWAL", self.now, parent=parent)
        self.assertEqual(409, self.put(correction))
        self.assertEqual(201, self.put(notice))
        self.assertEqual(201, self.put(other))  # No role claims at this untrusted endpoint.
        self.assertEqual(201, self.put(correction))
        self.assertEqual((200, b"\n".join([notice, other, correction])), self.request("GET", "/v1/notices"))

    def test_mail_routing_and_no_plaintext_checkin(self):
        recipient, parent = "a" * 64, "b" * 32
        bad = sign(self.key, "CHECK_IN", self.now, "private status", recipient=recipient)
        self.assertEqual(422, self.put(bad))
        receipt = sign(self.key, "RECEIPT", self.now, recipient=recipient, parent=parent)
        self.assertEqual(201, self.put(receipt))
        self.assertEqual((200, receipt), self.request("GET", "/v1/mail/" + recipient))
        self.assertEqual((200, receipt), self.request("GET", "/v1/receipts/" + parent))
        self.assertEqual((200, b""), self.request("GET", "/v1/receipts/" + "0" * 32))
        for path in ["/v1/reports", "/v1/notices", "/v1/mail/" + "d" * 64]:
            self.assertEqual((200, b""), self.request("GET", path))

    def test_local_address_beacons_and_their_receipts_never_enter_the_mailbox(self):
        recipient = "c" * 64
        for kind in ("ADDRESS_BEACON", "ADDRESS_RECEIPT"):
            for outward in ("0", "1"):
                with self.subTest(kind=kind, outward=outward):
                    wire = sign(self.key, kind, self.now, body="practice", recipient=recipient,
                                parent="d" * 32 if kind == "ADDRESS_RECEIPT" else "", outward=outward)
                    self.assertEqual(422, self.put(wire))
        self.assertEqual((200, b""), self.request("GET", "/v1/mail/" + recipient))
        self.assertEqual((200, b""), self.request("GET", "/v1/reports"))

    def test_limits_and_local_origin(self):
        self.assertEqual(413, self.put(b"a" * (server.MAX_WIRE + 1)))
        self.assertEqual(404, self.request("GET", "/v1/mail/invalid")[0])
        self.assertEqual(403, self.request("GET", "/v1/notices", headers={"Host": "other.test"})[0])
        self.assertEqual(403, self.request("GET", "/v1/notices", headers={"Origin": "https://other.test"})[0])
        for i in range(server.MAX_RECORDS):
            self.assertEqual(201, self.put(sign(self.key, "REQUEST", self.now, str(i))))
        self.assertEqual(507, self.put(sign(self.key, "REQUEST", self.now, "extra")))


if __name__ == "__main__":
    unittest.main()
