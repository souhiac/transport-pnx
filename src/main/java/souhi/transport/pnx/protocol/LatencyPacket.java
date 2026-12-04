package souhi.transport.pnx.protocol;

import io.netty.buffer.ByteBuf;

public final class LatencyPacket implements ProxyPacket {
  private long timestamp;
  private int upstream = -1;
  private int downstream = -1;

  public LatencyPacket() {}

  public LatencyPacket(long timestamp) {
    this.timestamp = timestamp;
  }

  public LatencyPacket(long timestamp, int upstream) {
    this.timestamp = timestamp;
    this.upstream = upstream;
  }

  @Override
  public int pid() {
    return ProxyProtocolInfo.LATENCY_PACKET;
  }

  @Override
  public ProxyPacket copy() {
    return new LatencyPacket();
  }

  @Override
  public void encodePayload(ByteBuf out) {
    out.writeLongLE(this.timestamp);
    out.writeIntLE(this.upstream);
    out.writeIntLE(this.downstream);
  }

  @Override
  public void decodePayload(ByteBuf in) {
    this.timestamp = in.readLongLE();
    this.upstream = in.readIntLE();
    this.downstream = in.readIntLE();
  }

  public long getTimestamp() {
    return this.timestamp;
  }

  public int getUpstream() {
    return this.upstream;
  }

  public int getDownstream() {
    return this.downstream;
  }

  public boolean isResponse() {
    return this.upstream >= 0;
  }
}

