package souhi.transport.pnx.security;

import io.netty.buffer.ByteBuf;
import souhi.transport.pnx.protocol.HandshakePacket;
import souhi.transport.pnx.protocol.HandshakeResponsePacket;

public final class EncryptionContext {
  public static final int CLIENT_TO_SERVER = 0;
  public static final int SERVER_TO_CLIENT = 1;

  private final TransportHandshake handshake;
  private HandshakePacket clientHandshake;
  private TransportCipher sendCipher;
  private TransportCipher receiveCipher;
  private long sendSequence;
  private long receiveSequence;

  public HandshakeResponsePacket acceptClientHandshake(HandshakePacket request) {
    if (this.isEstablished()) {
      throw new IllegalStateException("Transport handshake is already established");
    }
    HandshakeResponsePacket response = this.handshake.createServerResponse(request);
    SessionKeys keys = this.handshake.deriveSessionKeys(request, response);
    this.sendCipher = new TransportCipher(keys.serverToClient(), SERVER_TO_CLIENT);
    this.receiveCipher = new TransportCipher(keys.clientToServer(), CLIENT_TO_SERVER);
    this.sendSequence = 0;
    this.receiveSequence = 0;
    return response;
  }

  public EncryptionContext(TransportHandshake handshake) {
    this.handshake = handshake;
  }

  public HandshakePacket createClientHandshake() {
    this.clientHandshake = this.handshake.createClientHandshake();
    return this.clientHandshake;
  }

  public void acceptServerResponse(HandshakeResponsePacket response) {
    if (this.clientHandshake == null) {
      throw new IllegalStateException("Transport handshake was not started");
    }

    SessionKeys keys = this.handshake.deriveSessionKeys(this.clientHandshake, response);
    this.sendCipher = new TransportCipher(keys.clientToServer(), CLIENT_TO_SERVER);
    this.receiveCipher = new TransportCipher(keys.serverToClient(), SERVER_TO_CLIENT);
    this.sendSequence = 0;
    this.receiveSequence = 0;
  }

  public byte[] encrypt(byte[] payload) {
    this.requireEstablished();
    return this.sendCipher.encrypt(payload, this.sendSequence++);
  }

  public byte[] decrypt(ByteBuf frame) {
    this.requireEstablished();
    byte[] payload = this.receiveCipher.decrypt(frame, this.receiveSequence);
    ++this.receiveSequence;
    return payload;
  }

  public boolean isEstablished() {
    return this.sendCipher != null;
  }

  private void requireEstablished() {
    if (!this.isEstablished()) {
      throw new IllegalStateException("Transport session is not established");
    }
  }
}

