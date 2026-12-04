package souhi.transport.pnx.protocol;

import io.netty.buffer.ByteBuf;
import org.cloudburstmc.protocol.common.util.VarInts;

/**
 * Prototype pool for Transport packets.
 *
 * <p>This mirrors PocketMine's pool: one prototype is registered for every packet ID and a fresh
 * copy is returned for every decode.
 */
public final class PacketPool {
  private static PacketPool instance;

  private final ProxyPacket[] pool = new ProxyPacket[256];

  public static PacketPool getInstance() {
    if (instance == null) {
      instance = new PacketPool();
    }

    return instance;
  }

  public PacketPool() {
    this.registerPacket(new LoginPacket());
    this.registerPacket(new DisconnectPacket());
    this.registerPacket(new ForwardPacket());
    this.registerPacket(new HandshakePacket());
    this.registerPacket(new LatencyPacket());
    this.registerPacket(new HandshakeResponsePacket());
  }

  public void registerPacket(ProxyPacket packet) {
    this.pool[packet.pid()] = packet;
  }

  public ProxyPacket getPacket(ByteBuf buffer) {
    return this.getPacket(buffer, buffer.readerIndex());
  }

  public ProxyPacket getPacket(ByteBuf buffer, int offset) {
    ByteBuf reader = buffer.duplicate();
    reader.readerIndex(offset);
    int pid = VarInts.readUnsignedInt(reader);
    return this.getPacketById(pid);
  }

  public ProxyPacket getPacketById(int pid) {
    return pid >= 0 && pid < this.pool.length && this.pool[pid] != null
        ? this.pool[pid].copy()
        : null;
  }
}

