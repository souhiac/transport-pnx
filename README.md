# Souhi Transport for PowerNukkitX

`transport-pnx` is the PowerNukkitX backend for Souhi's shared Transport v2 protocol. It replaces the RakNet path between WaterdogPE and PowerNukkitX with a persistent, encrypted TCP connection while passing Bedrock batches to PNX's normal session and packet handlers.

> The protocol is shared with [`transport-wd`](https://github.com/souhiac/transport-wd). Both projects must use the same secret key.

## Architecture

```mermaid
flowchart LR
    C[Bedrock client] --> W[WaterdogPE<br/>transport-wd]
    W <-->|TCP + Transport packets| T[transport-pnx]
    T --> N[PNX Bedrock pipeline]
    N --> S[PNX BedrockServerSession]
```

```mermaid
sequenceDiagram
    participant W as WaterdogPE
    participant T as Transport PNX
    participant P as BedrockServerSession
    W->>T: TCP connect
    W->>T: HandshakePacket(v2, nonce, HMAC proof)
    T-->>W: HandshakeResponsePacket(v2, nonce, HMAC proof)
    Note over W,T: Derive directional ChaCha20-Poly1305 keys
    W->>T: Encrypted LoginPacket
    T->>P: Create the forwarded PNX session
    W->>T: ForwardPacket(compressed Bedrock batch)
    T->>P: Compression, batch and packet codecs
    P-->>T: Outgoing compressed Bedrock batch
    T-->>W: Encrypted ForwardPacket
```

The PNX network interface keeps native session handling and player packet processing in PNX. Each forwarded connection has its own Bedrock session, transport encryption state and player address.

### Network pipeline

```text
LengthFieldBasedFrameDecoder
LengthFieldPrepender
ProxyPacketCodec
ProxyFrameCodec
CompressionCodec
BedrockBatchDecoder / BedrockBatchEncoder
BedrockPacketCodec_v3
BedrockPeer
```

Inbound frames are length-checked, authenticated and decrypted before the compressed Bedrock batch enters the PNX pipeline. PNX decodes and dispatches each packet to its normal server session. Outbound packets follow the same pipeline in reverse and retain their Bedrock batch compression.

## Transport v2 protocol

| ID | Packet | Direction | Payload |
|---:|---|---|---|
| `0x01` | `LoginPacket` | WaterdogPE → PNX | Player address, protocol, XUID, username and compressed client data |
| `0x02` | `DisconnectPacket` | Both | UTF-8 reason |
| `0x03` | `ForwardPacket` | Both | One compressed Bedrock batch |
| `0x04` | `HandshakePacket` | WaterdogPE → PNX | Version, capabilities, 16-byte nonce and HMAC-SHA-256 proof |
| `0x05` | `LatencyPacket` | Both | Timestamp and latency values |
| `0x08` | `HandshakeResponsePacket` | PNX → WaterdogPE | Version, capabilities, both nonces and HMAC-SHA-256 proof |

The handshake authenticates both peers before login metadata is accepted. HKDF-SHA-256 derives separate keys for each direction. ChaCha20-Poly1305 authenticates every frame with a sequence number and direction-bound data; the shared secret is never sent over TCP.

## Compression

`ForwardPacket` carries the compressed Bedrock batch. This backend uses the Zlib compression negotiated by the PNX Bedrock pipeline and forwards the batch without decompressing and recompressing it in the transport layer. Waterdog and PNX must use compatible Bedrock compression settings.

## Configuration

```yaml
secret-key: "change-me"
bind-address: 0.0.0.0
port: 19134
max-frame-bytes: 2097152
handshake-timeout-seconds: 5
tcp-no-delay: true
allow-unsigned-proxy-login: true
disable-native-network: true
```

On first startup, an empty key or `change-me` is replaced with a generated 256-bit key. Copy that value to `transport-wd`. Restrict the TCP port to connections from WaterdogPE.

The PNX proxy-auth provider is global. `allow-unsigned-proxy-login` permits the self-signed identity created from trusted Waterdog login metadata. Keep the backend private and leave `disable-native-network: true` so public clients cannot bypass the proxy and reach PNX's native listener.

## Installation

1. Build the plugin with `./gradlew.bat assemble` (Windows) or `./gradlew assemble` (Linux/macOS). This creates `build/libs/transport-pnx-1.0.0.jar`.
2. Copy the JAR into the PNX `plugins/` directory.
3. Start PowerNukkitX with the JVM module opens required by its plugin event compiler:

   ```powershell
   java --add-opens=java.base/java.lang=ALL-UNNAMED `
        --add-opens=java.base/java.io=ALL-UNNAMED `
        --add-opens=java.base/java.net=ALL-UNNAMED `
        -jar powernukkitx.jar --skip-setup --accept-license --language eng
   ```

4. Configure the generated key and matching TCP address and port in `transport-wd`.

## Build and releases

```powershell
.\gradlew.bat clean assemble
```

GitHub Actions builds on pushes to `main` and pull requests. Updating the version in `src/main/resources/plugin.yml` and `build.gradle.kts` creates a matching `v*` tag and GitHub release. The release includes the built plugin JAR.

## Validation

- The Gradle build completes against PowerNukkitX `3.0.6-SNAPSHOT`.
- A live Waterdog-to-PNX session decoded and dispatched `PlayerAuthInput`, `Interact` and `InventoryTransaction` packets.
- Movement, attacks and an inventory transaction were confirmed working in game.
- The repository does not yet include an automated test suite.
