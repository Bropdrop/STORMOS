"""Exercise the untethered carrier with real OpenSSH and a synthetic signed report on one Linux host."""
from contextlib import ExitStack, closing
import getpass
import http.client
from http.server import HTTPServer
import os
from pathlib import Path
import shutil
import socket
import subprocess
import tempfile
import threading
import time
import unittest

from cryptography.hazmat.primitives.asymmetric import ec

import server
from test_server import sign


def free_port():
    with closing(socket.socket()) as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


def stop(proc):
    if proc.poll() is None:
        proc.terminate()
        try:
            proc.wait(timeout=3)
        except subprocess.TimeoutExpired:
            proc.kill()
            proc.wait()


def await_port(port, process):
    deadline = time.monotonic() + 5
    while process.poll() is None and time.monotonic() < deadline:
        try:
            with socket.create_connection(("127.0.0.1", port), timeout=0.25):
                return
        except OSError:
            time.sleep(0.03)
    raise RuntimeError("Test SSH server or local forwarding socket did not start")


class RecoveredInternetCarrierTest(unittest.TestCase):
    def test_disconnected_reject_wrong_host_then_carry_signed_report(self):
        sshd = shutil.which("sshd") or "/usr/sbin/sshd"
        with tempfile.TemporaryDirectory(prefix="storm-ssh-") as tmp, ExitStack() as end:
            folder = Path(tmp)
            # Distinct loopback IPs represent a phone and an operator host in one kernel.
            endpoint = HTTPServer(("127.0.0.2", 0), server.Handler)
            end.callback(endpoint.server_close)
            endpoint.mailbox = server.Mailbox()
            worker = threading.Thread(target=endpoint.serve_forever, daemon=True)
            worker.start()
            end.callback(worker.join)
            end.callback(endpoint.shutdown)
            port = endpoint.server_port
            ssh_port = free_port()
            while ssh_port == port:
                ssh_port = free_port()
            user = getpass.getuser()
            for name in ["host", "client", "wrong"]:
                subprocess.run(["ssh-keygen", "-q", "-t", "ed25519", "-N", "", "-f", str(folder / name)], check=True)
            conf = folder / "sshd_config"
            conf.write_text(f"""Port {ssh_port}
ListenAddress 127.0.0.1
HostKey {folder}/host
AuthorizedKeysFile {folder}/client.pub
PidFile {folder}/pid
AllowUsers {user}
StrictModes no
PasswordAuthentication no
KbdInteractiveAuthentication no
UsePAM no
AllowTcpForwarding local
PermitOpen 127.0.0.2:{port}
GatewayPorts no
MaxSessions 0
""")
            daemon = subprocess.Popen([sshd, "-D", "-e", "-f", str(conf)], stderr=subprocess.DEVNULL)
            end.callback(stop, daemon)
            await_port(ssh_port, daemon)

            def request(method, path, body=None):
                with closing(http.client.HTTPConnection("127.0.0.1", port, timeout=3)) as client:
                    client.request(method, path, body, {"Content-Type": server.MEDIA})
                    response = client.getresponse()
                    return response.status, response.read()

            with self.assertRaises(ConnectionRefusedError):
                request("GET", "/v1/notices")
            pins = folder / "known_hosts"
            ssh = ["ssh", "-F", os.devnull, "-nNT", "-p", str(ssh_port), "-i", str(folder / "client"),
                   "-o", "IdentitiesOnly=yes", "-o", "BatchMode=yes", "-o", "StrictHostKeyChecking=yes",
                   "-o", "HostKeyAlias=storm-drill", "-o", "HostKeyAlgorithms=ssh-ed25519",
                   "-o", "GlobalKnownHostsFile=" + os.devnull, "-o", "UserKnownHostsFile=" + str(pins),
                   "-o", "ExitOnForwardFailure=yes", "-L", f"127.0.0.1:{port}:127.0.0.2:{port}",
                   user + "@127.0.0.1"]

            def pin(name):
                pub = (folder / (name + ".pub")).read_text().split()[:2]
                pins.write_text("storm-drill " + " ".join(pub) + "\n")

            pin("wrong")
            failed = subprocess.run(ssh, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE, timeout=6)
            self.assertNotEqual(0, failed.returncode)
            self.assertIn(b"Host key verification failed", failed.stderr)
            self.assertFalse(endpoint.mailbox.records)

            pin("host")
            carrier = subprocess.Popen(ssh, stderr=subprocess.DEVNULL)
            end.callback(stop, carrier)
            await_port(port, carrier)
            now = int(time.time() * 1000)
            report = sign(ec.generate_private_key(ec.SECP256R1()), "REQUEST", now, "Exercise water request")
            self.assertEqual((201, b""), request("POST", "/v1/records", report))
            self.assertEqual((200, b""), request("POST", "/v1/records", report))
            self.assertEqual((200, report), request("GET", "/v1/reports"))
            stop(carrier)
            with self.assertRaises(ConnectionRefusedError):
                request("GET", "/v1/reports")
            self.assertEqual(1, len(endpoint.mailbox.records))


if __name__ == "__main__":
    unittest.main(verbosity=2)
