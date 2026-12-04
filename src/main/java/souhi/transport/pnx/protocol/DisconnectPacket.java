package souhi.transport.pnx.protocol;

import io.netty.buffer.ByteBuf;
import java.nio.charset.StandardCharsets;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public final class DisconnectPacket implements ProxyPacket {
  private String reason = "";

  @Override
  public int pid() {
    return ProxyProtocolInfo.DISCONNECT_PACKET;
  }

  @Override
  public ProxyPacket copy() {
    return new DisconnectPacket();
  }

  @Override
  public void encodePayload(ByteBuf out) {
    if (this.reason != null && !this.reason.isEmpty()) {
      out.writeCharSequence(this.reason, StandardCharsets.UTF_8);
    }
  }

  @Override
  public void decodePayload(ByteBuf in) {
    int length = in.readableBytes();

    if (length == 0) {
      this.reason = "";
      return;
    }

    this.reason = in.readCharSequence(length, StandardCharsets.UTF_8).toString();
  }

}

