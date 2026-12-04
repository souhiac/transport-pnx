package souhi.transport.pnx.protocol;

import io.netty.buffer.ByteBuf;

public final class HandshakeResponsePacket implements ProxyPacket {
  private int version = ProxyProtocolInfo.PROTOCOL_VERSION;
  private int capabilities = ProxyProtocolInfo.CAPABILITY_ENCRYPTION;
  private byte[] clientNonce = new byte[0];
  private byte[] serverNonce = new byte[0];
  private byte[] proof = new byte[0];

  public HandshakeResponsePacket() {}

  public HandshakeResponsePacket(
      int capabilities, byte[] clientNonce, byte[] serverNonce, byte[] proof

  ) {
    this.capabilities = capabilities;
    this.clientNonce = clientNonce;
    this.serverNonce = serverNonce;
    this.proof = proof;
  }

  @Override
  public int pid() {
    return ProxyProtocolInfo.HANDSHAKE_RESPONSE_PACKET;
  }

  @Override
  public ProxyPacket copy() {
    return new HandshakeResponsePacket();
  }

  @Override
  public void encodePayload(ByteBuf out) {
    out.writeByte(this.version);
    out.writeByte(this.capabilities);
    out.writeBytes(this.clientNonce);
    out.writeBytes(this.serverNonce);
    out.writeBytes(this.proof);
  }

  @Override
  public void decodePayload(ByteBuf in) {
    if (in.readableBytes() < 66) {
      throw new IllegalArgumentException("Invalid Transport v2 handshake response length");
    }

    this.version = in.readUnsignedByte();
    this.capabilities = in.readUnsignedByte();
    this.clientNonce = new byte[16];
    this.serverNonce = new byte[16];
    this.proof = new byte[32];
    in.readBytes(this.clientNonce);
    in.readBytes(this.serverNonce);
    in.readBytes(this.proof);
  }

  public int getVersion() {
    return this.version;
  }

  public int getCapabilities() {
    return this.capabilities;
  }

  public byte[] getClientNonce() {
    return this.clientNonce;
  }

  public byte[] getServerNonce() {
    return this.serverNonce;
  }

  public byte[] getProof() {
    return this.proof;
  }
}

