package souhi.transport.pnx.protocol;

import io.netty.buffer.ByteBuf;
import java.nio.charset.StandardCharsets;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public final class LoginPacket implements ProxyPacket {
  private String ip = "";
  private int port;
  private int protocol;
  private String xuid = "";
  private String username = "";
  private byte[] compressedClientData = new byte[0];

  public LoginPacket(String ip, int port) {
    this.ip = ip;
    this.port = port;
  }

  public LoginPacket(
      String ip,
      int port,
      int protocol,
      String xuid,
      String username,
      byte[] compressedClientData

  ) {
    this.ip = ip;
    this.port = port;
    this.protocol = protocol;
    this.xuid = xuid;
    this.username = username;
    this.compressedClientData = compressedClientData != null ? compressedClientData : new byte[0];
  }

  @Override
  public int pid() {
    return ProxyProtocolInfo.LOGIN_PACKET;
  }

  @Override
  public ProxyPacket copy() {
    return new LoginPacket();
  }

  @Override
  public void encodePayload(ByteBuf out) {
    byte[] ipBytes = this.ip.getBytes(StandardCharsets.UTF_8);
    out.writeShort(ipBytes.length);
    out.writeBytes(ipBytes);
    out.writeShort(this.port & 0xFFFF);
    out.writeInt(this.protocol);
    out.writeByte(1); // transport login metadata format

    byte[] xuidBytes = this.xuid.getBytes(StandardCharsets.UTF_8);
    out.writeShort(xuidBytes.length);
    out.writeBytes(xuidBytes);

    byte[] usernameBytes = this.username.getBytes(StandardCharsets.UTF_8);
    out.writeShort(usernameBytes.length);
    out.writeBytes(usernameBytes);

    out.writeInt(this.compressedClientData.length);
    out.writeBytes(this.compressedClientData);
  }

  @Override
  public void decodePayload(ByteBuf in) {
    int ipLength = in.readUnsignedShort();

    if (ipLength > in.readableBytes() - 2) {
      throw new IllegalArgumentException("Invalid LoginPacket IP length: " + ipLength);
    }

    byte[] ipBytes = new byte[ipLength];
    in.readBytes(ipBytes);
    this.ip = new String(ipBytes, StandardCharsets.UTF_8);
    this.port = in.readUnsignedShort();
    this.protocol = in.readInt();
    int metadataVersion = in.readUnsignedByte();

    if (metadataVersion != 1) {
      throw new IllegalArgumentException(
          "Unsupported LoginPacket metadata version: " + metadataVersion);
    }

    int xuidLength = in.readUnsignedShort();
    byte[] xuidBytes = new byte[xuidLength];
    in.readBytes(xuidBytes);
    this.xuid = new String(xuidBytes, StandardCharsets.UTF_8);

    int usernameLength = in.readUnsignedShort();
    byte[] usernameBytes = new byte[usernameLength];
    in.readBytes(usernameBytes);
    this.username = new String(usernameBytes, StandardCharsets.UTF_8);

    int clientDataLength = in.readInt();

    if (clientDataLength < 0 || clientDataLength > in.readableBytes()) {
      throw new IllegalArgumentException(
          "Invalid LoginPacket client data length: " + clientDataLength);
    }

    this.compressedClientData = new byte[clientDataLength];
    in.readBytes(this.compressedClientData);
  }

}

