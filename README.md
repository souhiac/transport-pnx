# Souhi Transport for PowerNukkitX

`transport-pnx` connects PowerNukkitX to WaterdogPE through Souhi Transport v2. It replaces the backend's native Bedrock listener with an authenticated TCP transport and passes Bedrock batches through PNX's normal session and packet handlers.

## Architecture

```mermaid
flowchart LR
    C[Bedrock client] <--> W[WaterdogPE<br/>transport-wd]
    W <-->|TCP + Transport v2| T[transport-pnx]
    T <--> N[PNX Bedrock pipeline]
    N <--> S[PNX player session]
```

Each TCP connection has its own encryption state and Bedrock session. Transport frames are length-prefixed, authenticated, decrypted, then passed to PNX's compression, batch, and packet codecs. PNX's normal network handlers process the decoded packets.

```mermaid
sequenceDiagram
    participant W as WaterdogPE
    participant T as transport-pnx
    participant P as PNX session
    W->>T: TCP connect
    W->>T: HandshakePacket + HMAC proof
    T-->>W: HandshakeResponsePacket + HMAC proof
    W->>T: Encrypted LoginPacket
    T->>P: Create the forwarded Bedrock session
    W->>T: Encrypted ForwardPacket(compressed batch)
    T->>P: Bedrock batch and packet pipeline
    P-->>T: Outgoing compressed Bedrock batch
    T-->>W: Encrypted ForwardPacket
```

## Transport v2 packets

| ID | Packet | Direction | Payload |
|---:|---|---|---|
| `0x01` | `LoginPacket` | WaterdogPE → PNX | Player address, protocol, XUID, username, compressed client data |
| `0x02` | `DisconnectPacket` | Both | UTF-8 reason |
| `0x03` | `ForwardPacket` | Both | Compressed Bedrock batch |
| `0x04` | `HandshakePacket` | WaterdogPE → PNX | Version, capabilities, client nonce, HMAC-SHA-256 proof |
| `0x05` | `LatencyPacket` | Both | Timestamp and latency values |
| `0x08` | `HandshakeResponsePacket` | PNX → WaterdogPE | Version, capabilities, both nonces, HMAC-SHA-256 proof |

The handshake authenticates both peers with a shared secret. HKDF-SHA-256 derives separate keys for each direction; ChaCha20-Poly1305 authenticates each frame and its sequence number. The secret itself is never sent over TCP.

## Build

Requires JDK 21 and access to the PowerNukkitX Maven repository.

```powershell
.\gradlew.bat assemble
```

The plugin JAR is `build/libs/transport-pnx-1.0.0-SNAPSHOT.jar`.

## Install and configure

1. Copy the JAR into the PNX `plugins` directory.
2. Start PNX with the JVM module opens required by its plugin event compiler:

   ```powershell
   java --add-opens=java.base/java.lang=ALL-UNNAMED `
        --add-opens=java.base/java.io=ALL-UNNAMED `
        --add-opens=java.base/java.net=ALL-UNNAMED `
        -jar powernukkitx.jar --skip-setup --accept-license --language eng
   ```

3. On first startup, the plugin generates a 256-bit `secret-key` in `plugins/transport-pnx/config.yml`. Configure the same key in `transport-wd`.
4. Configure the Waterdog downstream to connect to the PNX host and the TCP `port` below.
5. Restrict the backend port to Waterdog with a firewall.

Default PNX configuration:

```yaml
secret-key: "change-me" # generated and saved on first startup
bind-address: 0.0.0.0
port: 19134
max-frame-bytes: 2097152
handshake-timeout-seconds: 5
tcp-no-delay: true
allow-unsigned-proxy-login: true
disable-native-network: true
```

`disable-native-network` shuts down PNX's native Bedrock listener after the plugin replaces its network interface. `allow-unsigned-proxy-login` installs a server-wide PNX proxy-auth provider that accepts the self-signed identity created from trusted Waterdog metadata. Keep the backend private and leave native networking disabled unless you have accounted for that global authentication policy.

## Validation

- `assemble` succeeds against the PNX `3.0.6-SNAPSHOT` server artifact.
- A live Waterdog-to-PNX session decoded and dispatched `PlayerAuthInput`, `Interact`, and `InventoryTransaction` packets.
- Movement, attacks, and an inventory transaction were confirmed working in game.
- The repository has no automated test suite yet.
