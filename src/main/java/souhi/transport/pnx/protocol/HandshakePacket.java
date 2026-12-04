package souhi.transport.pnx.protocol;

import io.netty.buffer.ByteBuf;

public final class HandshakePacket implements ProxyPacket {
  private int version = ProxyProtocolInfo.PROTOCOL_VERSION;
  private int capabilities = ProxyProtocolInfo.CAPABILITY_ENCRYPTION;
  private byte[] clientNonce = new byte[0];
  private byte[] proof = new byte[0];

  public HandshakePacket() {}

  public HandshakePacket(int version, int capabilities, byte[] clientNonce, byte[] proof) {
    this.version = version;
    this.capabilities = capabilities;
    this.clientNonce = clientNonce;
    this.proof = proof;
  }

  @Override
  public int pid() {
    return ProxyProtocolInfo.HANDSHAKE_PACKET;
  }

  @Override
  public ProxyPacket copy() {
    return new HandshakePacket();
  }

  @Override
  public void encodePayload(ByteBuf out) {
    out.writeByte(this.version);
    out.writeByte(this.capabilities);
    out.writeBytes(this.clientNonce);
    out.writeBytes(this.proof);
  }

  @Override
  public void decodePayload(ByteBuf in) {
    if (in.readableBytes() < 50) {
      throw new IllegalArgumentException("Invalid Transport v2 handshake length");
    }

    this.version = in.readUnsignedByte();
    this.capabilities = in.readUnsignedByte();
    this.clientNonce = new byte[16];
    this.proof = new byte[32];
    in.readBytes(this.clientNonce);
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

  public byte[] getProof() {
    return this.proof;
  }
}

