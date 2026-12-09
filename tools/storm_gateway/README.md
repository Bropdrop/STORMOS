# Storm Mode loopback drill gateway

This mailbox lets debug phones practice getting a signed bulletin into the neighborhood, transferring an approved report out, and returning the chosen family contact's signed receipt. It runs in memory on the exercise host. Use synthetic records. Stopping the process clears it. The operator can see the contents of approved public reports and notices, ciphertext length, public signing keys, recipient fingerprints, times and references for private traffic. Anyone with access to the exercise host can read or alter its mailbox.

## Set up the exercise

You need the debug APK and an exercise host with Python 3 and the `cryptography` package. Choose the field or bench connection below. Start the mailbox on the host before either exercise.

```sh
python3 -m venv /tmp/storm-drill-env
. /tmp/storm-drill-env/bin/activate
python3 -m pip install cryptography
python3 tools/storm_gateway/server.py
```

### Field connection over recovered internet

1. **Provision before the drill.** Use an operator-controlled host reachable by C over the planned cellular or Wi-Fi route, optionally over the team's VPN. Run the Python mailbox on that host's loopback. Give C and family phone D separate client keys for a dedicated SSH forwarding account. On the host, scope that account to local TCP forwarding and `PermitOpen 127.0.0.1:8787`, with `MaxSessions 0`, public-key authentication, no agent or X11 forwarding, and no remote forwarding. Keep port 8787 off the public interface.
2. **Prepare the phones.** Install Termux from its official installation instructions on C and D. In Termux, run `pkg install openssh`, then `mkdir -p ~/.ssh && chmod 700 ~/.ssh` and `ssh-keygen -t ed25519 -f ~/.ssh/storm_drill`. Register only each phone's **public** `storm_drill.pub` with the operator. Obtain a known-hosts line of the form `storm-drill ssh-ed25519 <operator-host-public-key>` from the organizer by an independent channel. Put it in `~/.ssh/storm_known_hosts` on each phone and compare `ssh-keygen -lf ~/.ssh/storm_known_hosts` to the operator's published exercise fingerprint. The SSH host key authenticates the carrier. Storm Mode still authenticates authors and recipients with their separate signed contact cards. [Termux installation](https://github.com/termux/termux-app#installation)
3. **Disconnect A, B and C from infrastructure.** Keep Nearby permissions and local radios available. With all USB tunnels removed and the SSH client stopped, carry A's selected item to B, then B's copy to C. Record the item ID and C's local storage acknowledgement. A manual gateway export on C should report a connection failure.
4. **Restore internet only to C among those three phones.** In C's Termux session, substitute the operator's real, approved SSH account and host for the placeholder. Run the command below. Enter the phone's key passphrase if prompted. Leave the session open, switch back to Storm Mode, then explicitly select the item and tap export. A and B remain offline. D, outside the outage, uses its own carrier to fetch, confirm and export a receipt. C manually fetches the signed receipt, closes its carrier, then sends the receipt back via B over Nearby.
5. **End the connection.** Press Ctrl-C in each Termux session after its transfers. If Android suspends Termux during the exercise, reopen it and establish the carrier again before manually retrying the item. A host-key mismatch or occupied local port is a failed setup. Resolve it with the operator before exporting. [OpenSSH local port forwarding](https://man.openbsd.org/ssh#L) · [OpenSSH server restrictions](https://man.openbsd.org/sshd_config#PermitOpen)

```sh
ssh -F /dev/null -NT -i ~/.ssh/storm_drill \
  -o IdentitiesOnly=yes -o ExitOnForwardFailure=yes \
  -o HostKeyAlias=storm-drill -o HostKeyAlgorithms=ssh-ed25519 \
  -o StrictHostKeyChecking=yes -o GlobalKnownHostsFile=/dev/null \
  -o UserKnownHostsFile=~/.ssh/storm_known_hosts \
  -o ServerAliveInterval=20 -o ServerAliveCountMax=2 \
  -L 127.0.0.1:8787:127.0.0.1:8787 USER@OPERATOR_HOST
```

SSH listens on C's loopback and carries connections over C's recovered infrastructure link. The second loopback address resolves on the operator's host. No USB, port forwarding on the Android router, APK rebuild or app-level host configuration is required. Keep the exercise phone under operator control because other local apps can access its loopback port.

### USB bench connection

For the bench alternative, install Android platform tools. In a second terminal, substitute the device serials from `adb devices`. Connect only phones that will act as the gateway, family recipient or drill notice issuer. Each tunnel points to the same host process.

```sh
adb -s GATEWAY_SERIAL reverse tcp:8787 tcp:8787
adb -s FAMILY_SERIAL reverse tcp:8787 tcp:8787
adb -s NOTICE_ISSUER_SERIAL reverse tcp:8787 tcp:8787
```

The phone always connects to `127.0.0.1:8787`. Each transfer requires a tap with Storm Mode enabled. Release builds disable the connector. A USB tunnel proves the local endpoint exchange. An actual online partner, internet delivery and mobile radio range require separate field evidence.

## Run the exercises

* **Bulletin into the neighborhood.** On the importing phone, compare the drill issuer's full card fingerprint with the organizer's independent copy and pin the appropriate role. The centre role can issue centre notices. The municipal/provincial role can issue civic notices and closures. On the issuer phone, post the notice with outward permission, then select it for gateway export. On the gateway phone, import signed notices. Repeat after a signed correction or withdrawal. Upload the original notice before its update. Each receiving phone evaluates the signature and its own local role assignments.
* **Report out.** The participant chooses outward permission on the specific report at creation. The gateway operator selects that report and exports it. To inspect the approved public wires on the drill host, use `curl --noproxy '*' http://127.0.0.1:8787/v1/reports`. Re-exporting an unchanged, active record returns the existing record.
* **Private family round trip.** Pair sender A and family phone D in both directions, checking their card fingerprints. A selects D, enables outward permission and creates a check-in. Use the Nearby transfer controls to carry the sealed item from A to B and then C. C exports that item. D fetches its private mailbox, opens the check-in, chooses outward permission on the confirmation and exports the signed receipt. C fetches its mailbox again to retrieve receipts for check-ins it previously uploaded. C selects the receipt to send back through B to A. A recognizes delivery when the receipt matches D's key, A's identity and the original message. If A has its own tunnel, A may fetch its receipt directly.

For the USB bench exercise, remove the tunnels when it ends.

```sh
adb -s GATEWAY_SERIAL reverse --remove tcp:8787
adb -s FAMILY_SERIAL reverse --remove tcp:8787
adb -s NOTICE_ISSUER_SERIAL reverse --remove tcp:8787
```

## Repeatable checks

Run the endpoint tests in the Python environment above. The debug JVM suite includes the interoperability test and requires the same Python environment. The test starts and stops its own Python mailbox on an OS-assigned loopback port. It uses the app's actual signed envelopes, state store and HTTP client with separate JVM identities and a simulated Nearby handoff.

```sh
python3 -m unittest discover -v -s tools/storm_gateway
./gradlew :app:testDebugUnitTest --tests '*StormGatewayDrillTest' --rerun-tasks
```

The separate Linux carrier drill uses real `ssh`, `sshd` and `ssh-keygen`, temporary keys and two isolated loopback addresses. It checks an unavailable local gateway before recovery, rejects a mismatched SSH host key, posts a signed record over an authenticated forward, retries it, reads it back and verifies the route closes. It does not contact an external host. Android process lifetime, actual cellular reconnection and physical Nearby transfers remain field checks.

```sh
python3 tools/storm_gateway/tunnel_drill.py
```

## Endpoint contract

| Method and path | Behavior |
|---|---|
| `POST /v1/records` | Accept one signed S1 wire with immutable outward consent, a valid lifetime and content-derived ID. Return 201 for storage or 200 for a duplicate. A missing bulletin parent returns 409 and a full mailbox returns 507. |
| `GET /v1/notices` | Offer signed centre notices, public bulletins, closures and their amendments. The phone checks authority and source against its local pins. |
| `GET /v1/reports` | Return publicly exportable request, offer, reply and resolution records for the local operator. |
| `GET /v1/mail/<fingerprint>` | Return sealed check-ins and signed receipts addressed to that public signing-key fingerprint. |
| `GET /v1/receipts/<ids>` | Return signed receipts for specified comma-separated check-in IDs. The phone sends references only for records it previously exported and validates both signers against its local parent. |

Successful GET bodies contain newline-delimited ASCII wires. The content type is `application/vnd.pollen.storm-v1`. Both sides bound an envelope to 16 KiB and the endpoint holds up to 64 active records. A retry after a lost response is safe. Expired records are purged on the next request. No query carries a contact name or a private check-in's plaintext. A receipt certifies that the chosen phone decrypted and confirmed the specific check-in. It makes no claim about dispatch, assistance or the recipient's physical circumstances.

Address beacons and their receipts are local Nearby items. The mailbox rejects both kinds. The adapter targets this exercise endpoint. The checked MeshAI implementation uses a different Nearby service ID, ECDH handshake and node advertisements. No compatible, authorized live partner endpoint or signed civic feed was supplied for this pilot. [MeshAI Nearby implementation at the reviewed revision](https://github.com/androidok/MeshAI/blob/6264b8c1618417c498290a0cc94e4e777e5a7fea/NearbyLayer.kt)
