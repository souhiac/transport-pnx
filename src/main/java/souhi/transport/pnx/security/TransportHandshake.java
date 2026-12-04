package souhi.transport.pnx.security;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import souhi.transport.pnx.protocol.HandshakePacket;
import souhi.transport.pnx.protocol.HandshakeResponsePacket;
import souhi.transport.pnx.protocol.ProxyProtocolInfo;

public final class TransportHandshake {
  private static final int NONCE_LENGTH = 16;
  private static final String PROTOCOL_LABEL = "Transport/handshake/v2/";

  private final String secret;
  private final SessionKeyDeriver keyDeriver;
  private final SecureRandom random = new SecureRandom();

  public TransportHandshake(String secret) {
    this(secret, new SessionKeyDeriver());
  }

  public TransportHandshake(String secret, SessionKeyDeriver keyDeriver) {
    this.secret = secret == null ? "" : secret;
    this.keyDeriver = keyDeriver;
  }

  public HandshakePacket createClientHandshake() {
    byte[] nonce = new byte[NONCE_LENGTH];
    this.random.nextBytes(nonce);
    byte[] proof =
        createProof(
            "client",
            ProxyProtocolInfo.PROTOCOL_VERSION,
            ProxyProtocolInfo.CAPABILITY_ENCRYPTION,
            nonce);

    return new HandshakePacket(
        ProxyProtocolInfo.PROTOCOL_VERSION, ProxyProtocolInfo.CAPABILITY_ENCRYPTION, nonce, proof);
  }

  public boolean acceptsServerResponse(HandshakePacket request, HandshakeResponsePacket response) {
    return response.getVersion() == ProxyProtocolInfo.PROTOCOL_VERSION
        && (response.getCapabilities() & ProxyProtocolInfo.CAPABILITY_ENCRYPTION) != 0
        && MessageDigest.isEqual(request.getClientNonce(), response.getClientNonce())
        && MessageDigest.isEqual(
            createProof(
                "server",
                response.getVersion(),
                response.getCapabilities(),
                response.getClientNonce(),
                response.getServerNonce()),
            response.getProof());
  }

  public boolean acceptsClientHandshake(HandshakePacket request) {
    return request.getVersion() == ProxyProtocolInfo.PROTOCOL_VERSION
        && (request.getCapabilities() & ProxyProtocolInfo.CAPABILITY_ENCRYPTION) != 0
        && MessageDigest.isEqual(
            createProof(
                "client",
                request.getVersion(),
                request.getCapabilities(),
                request.getClientNonce()),
            request.getProof());
  }

  public HandshakeResponsePacket createServerResponse(HandshakePacket request) {
    if (!acceptsClientHandshake(request)) {
      throw new IllegalArgumentException("Transport client handshake authentication failed");
    }
    int capabilities = ProxyProtocolInfo.CAPABILITY_ENCRYPTION;
    byte[] serverNonce = new byte[NONCE_LENGTH];
    this.random.nextBytes(serverNonce);
    byte[] proof =
        createProof(
            "server",
            ProxyProtocolInfo.PROTOCOL_VERSION,
            capabilities,
            request.getClientNonce(),
            serverNonce);

    return new HandshakeResponsePacket(capabilities, request.getClientNonce(), serverNonce, proof);
  }

  public SessionKeys deriveSessionKeys(HandshakePacket request, HandshakeResponsePacket response) {
    if (!acceptsServerResponse(request, response)) {
      throw new IllegalArgumentException("Transport handshake response authentication failed");
    }

    return this.keyDeriver.derive(this.secret, request.getClientNonce(), response.getServerNonce());
  }

  private byte[] createProof(String role, int version, int capabilities, byte[]... nonces) {
    ByteBuffer data = ByteBuffer.allocate(128);
    byte[] prefix = (PROTOCOL_LABEL + role).getBytes(StandardCharsets.UTF_8);
    data.put(prefix).put((byte) version).put((byte) capabilities);

    for (byte[] nonce : nonces) {
      data.put(nonce);
    }

    byte[] message = new byte[data.position()];
    data.flip();
    data.get(message);
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(this.secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return mac.doFinal(message);
    } catch (Exception exception) {
      throw new IllegalStateException("Unable to authenticate Transport handshake", exception);
    }
  }
}

