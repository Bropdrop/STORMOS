"""Loopback-only Storm pilot mailbox. Run with python3 server.py on the drill host."""
import argparse
import base64
import binascii
import hashlib
import re
import time
from http.server import BaseHTTPRequestHandler, HTTPServer

from cryptography.exceptions import InvalidSignature, UnsupportedAlgorithm
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec


PORT = 8787
MAX_RECORDS = 64
MAX_WIRE = 16 * 1024
MEDIA = "application/vnd.pollen.storm-v1"
NOTICES = {"CENTRE", "CLOSURE", "NOTICE"}
AMENDMENTS = {"CORRECTION", "WITHDRAWAL"}
REPORTS = {"REQUEST", "OFFER", "REPLY", "RESOLVED"}
PRIVATE = {"CHECK_IN", "RECEIPT"}
MAIL_PATH = re.compile(r"/v1/mail/([a-f0-9]{64})")
RECEIPT_PATH = re.compile(r"/v1/receipts/([a-f0-9]{32}(?:,[a-f0-9]{32}){0,63})")
RECORD_ID = re.compile(r"[a-f0-9]{32}")
FINGERPRINT = re.compile(r"[a-f0-9]{64}")


def check_text(raw, limit):
    value = raw.decode("utf-8")
    if len(raw) > limit or any(ord(c) <= 31 or 127 <= ord(c) <= 159 or
                               0x202A <= ord(c) <= 0x202E or 0x2066 <= ord(c) <= 0x2069 for c in value):
        raise ValueError("invalid or oversized text")
    return value


def decode64(value):
    if not re.fullmatch(r"[a-zA-Z0-9_-]*", value):
        raise ValueError("invalid encoding")
    raw = base64.urlsafe_b64decode(value + "=" * (-len(value) % 4))
    if base64.urlsafe_b64encode(raw).decode("ascii").rstrip("=") != value:
        raise ValueError("noncanonical encoding")
    return raw


class Envelope:
    def __init__(self, wire, now):
        fields = wire.decode("ascii").split(".")
        (version, kind, record_id, issued, expires, signing_key, recipient,
         parent, outward, area, body, signature) = fields
        if version != "S1" or outward != "1" or kind not in NOTICES | AMENDMENTS | REPORTS | PRIVATE:
            raise ValueError("unsupported or local-only")
        if not all(re.fullmatch(r"[1-9][0-9]{0,14}", stamp) for stamp in (issued, expires)):
            raise ValueError("invalid time")
        issued, expires = int(issued), int(expires)
        if (expires <= now or issued > now + 300_000 or
                not 0 < expires - issued <= 30 * 24 * 60 * 60_000):
            raise ValueError("invalid lifetime")
        child = kind in AMENDMENTS | {"RECEIPT", "REPLY", "RESOLVED"}
        if (child and not RECORD_ID.fullmatch(parent)) or (not child and parent):
            raise ValueError("invalid reference")
        if kind in PRIVATE:
            if not FINGERPRINT.fullmatch(recipient) or area:
                raise ValueError("invalid private routing")
        elif recipient:
            raise ValueError("unexpected private routing")
        signed_body = ".".join([fields[1]] + fields[3:11]).encode("ascii")
        if hashlib.sha256(signed_body).hexdigest()[:32] != record_id:
            raise ValueError("invalid content ID")
        key_bytes = decode64(signing_key)
        key = serialization.load_der_public_key(key_bytes)
        if not isinstance(key, ec.EllipticCurvePublicKey) or not isinstance(key.curve, ec.SECP256R1):
            raise ValueError("invalid signing key")
        if key.public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo) != key_bytes:
            raise ValueError("noncanonical key")
        area_bytes = decode64(area)
        body_bytes = decode64(body)
        check_text(area_bytes, 192)
        text = check_text(body_bytes, 2048)
        if kind not in {"RECEIPT", "WITHDRAWAL", "RESOLVED"} and not text.strip():
            raise ValueError("empty text")
        if kind == "CHECK_IN":
            wrapped, nonce, ciphertext = (decode64(part) for part in body_bytes.decode("ascii").split(":"))
            if len(wrapped) != 256 or len(nonce) != 12 or not 17 <= len(ciphertext) <= 1040:
                raise ValueError("invalid encrypted envelope")
        elif kind == "RECEIPT" and body_bytes:
            raise ValueError("unexpected receipt body")
        key.verify(decode64(signature), wire[:wire.rindex(b".")], ec.ECDSA(hashes.SHA256()))
        self.id = record_id
        self.kind = kind
        self.recipient = recipient
        self.parent = parent
        self.issuer = hashlib.sha256(key_bytes).hexdigest()
        self.expires = expires
        self.wire = wire


class Mailbox:
    def __init__(self):
        self.records = {}

    def purge(self, now):
        self.records = {i: e for i, e in self.records.items() if e.expires > now}

    def put(self, wire, now):
        self.purge(now)
        item = Envelope(wire, now)
        if item.id in self.records:
            return 200  # Same signed content, possibly a different valid ECDSA signature.
        if item.kind in AMENDMENTS:
            parent = self.records.get(item.parent)
            if not parent or parent.kind not in NOTICES or parent.expires != item.expires:
                return 409
        if len(self.records) >= MAX_RECORDS:
            return 507
        self.records[item.id] = item
        return 201

    def read(self, path, now):
        self.purge(now)
        mail = MAIL_PATH.fullmatch(path)
        receipt_path = RECEIPT_PATH.fullmatch(path)
        requested = set(receipt_path[1].split(",")) if receipt_path else set()
        result = []
        for item in self.records.values():
            parent = self.records.get(item.parent)
            notice = item.kind in NOTICES or (item.kind in AMENDMENTS and parent and parent.kind in NOTICES)
            report = item.kind in REPORTS
            if (path == "/v1/reports" and report or path == "/v1/notices" and notice or
                    item.kind == "RECEIPT" and item.parent in requested or
                    mail and item.kind in PRIVATE and item.recipient == mail[1]):
                result.append(item.wire)
        return b"\n".join(result)


class Handler(BaseHTTPRequestHandler):
    # A single bounded, in-memory drill. No file, key, IP, body or path access log.
    def log_message(self, *args):
        pass

    def setup(self):
        super().setup()
        self.connection.settimeout(3)

    def reply(self, status, body=b""):
        self.send_response(status)
        self.send_header("Content-Type", MEDIA)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("Connection", "close")
        self.end_headers()
        self.wfile.write(body)

    def local_request(self):
        allowed_host = f"127.0.0.1:{self.server.server_port}"
        return self.headers.get_all("Host") == [allowed_host] and "Origin" not in self.headers

    def do_GET(self):
        if not self.local_request():
            return self.reply(403)
        if self.path not in {"/v1/notices", "/v1/reports"} and not MAIL_PATH.fullmatch(self.path) and not RECEIPT_PATH.fullmatch(self.path):
            return self.reply(404)
        self.reply(200, self.server.mailbox.read(self.path, int(time.time() * 1000)))

    def do_POST(self):
        if not self.local_request():
            return self.reply(403)
        if self.path != "/v1/records":
            return self.reply(404)
        if self.headers.get_all("Content-Type") != [MEDIA]:
            return self.reply(415)
        lengths = self.headers.get_all("Content-Length", [])
        if "Transfer-Encoding" in self.headers or len(lengths) != 1 or not re.fullmatch(r"[0-9]{1,5}", lengths[0]):
            return self.reply(400)
        size = int(lengths[0])
        if not 0 < size <= MAX_WIRE:
            return self.reply(413)
        try:
            wire = self.rfile.read(size)
            if len(wire) != size:
                return self.reply(400)
            status = self.server.mailbox.put(wire, int(time.time() * 1000))
        except (ValueError, UnicodeError, InvalidSignature, UnsupportedAlgorithm, binascii.Error):
            status = 422
        self.reply(status)


def create_server(port=PORT):
    server = HTTPServer(("127.0.0.1", port), Handler)
    server.mailbox = Mailbox()
    return server


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ephemeral", action="store_true", help="use an OS-assigned loopback port for automated tests")
    args = parser.parse_args()
    with create_server(0 if args.ephemeral else PORT) as server:
        print(f"Storm drill mailbox listening on 127.0.0.1:{server.server_port}. Ctrl-C clears all records.", flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass


if __name__ == "__main__":
    main()
