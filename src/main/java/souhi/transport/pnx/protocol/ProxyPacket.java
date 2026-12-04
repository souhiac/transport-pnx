package souhi.transport.pnx.protocol;

import io.netty.buffer.ByteBuf;
import org.cloudburstmc.protocol.common.util.VarInts;

public interface ProxyPacket {

  int pid();

  ProxyPacket copy();

  void encodePayload(ByteBuf out);

  void decodePayload(ByteBuf in);

  default void encode(ByteBuf out) {
    VarInts.writeUnsignedInt(out, this.pid());
    this.encodePayload(out);
  }

  default void decode(ByteBuf in) {
    int actualPid = VarInts.readUnsignedInt(in);

    if (actualPid != this.pid()) {
      throw new IllegalArgumentException("Expected packet ID " + this.pid() + ", got " + actualPid);
    }

    this.decodePayload(in);
  }
}

