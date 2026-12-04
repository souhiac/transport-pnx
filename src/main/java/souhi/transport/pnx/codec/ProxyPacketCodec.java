package souhi.transport.pnx.codec;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.CorruptedFrameException;
import io.netty.handler.codec.MessageToMessageCodec;
import java.util.List;
import souhi.transport.pnx.protocol.*;
import souhi.transport.pnx.security.EncryptionContext;

public final class ProxyPacketCodec extends MessageToMessageCodec<ByteBuf, ProxyPacket> {
  public static final String NAME = "proxy-packet-codec";
  private final EncryptionContext encryptionContext;
  private final int maxFrameBytes;

  public ProxyPacketCodec(EncryptionContext encryptionContext) {
    this(encryptionContext, ProxyProtocolInfo.MAX_FRAME_LENGTH);
  }

  public ProxyPacketCodec(EncryptionContext encryptionContext, int maxFrameBytes) {
    this.encryptionContext = encryptionContext;
    this.maxFrameBytes = maxFrameBytes;
  }

  @Override
  protected void encode(ChannelHandlerContext ctx, ProxyPacket msg, List<Object> out) {
    ByteBuf buf = ctx.alloc().ioBuffer();
    try {
      msg.encode(buf);

      if (buf.readableBytes() > this.maxFrameBytes) {
        throw new CorruptedFrameException("Transport frame exceeds configured limit");
      }

      if (this.encryptionContext.isEstablished() && !(msg instanceof HandshakeResponsePacket)) {
        out.add(Unpooled.wrappedBuffer(this.encryptionContext.encrypt(ByteBufUtil.getBytes(buf))));
      } else {
        out.add(buf.retain());
      }
    } finally {
      buf.release();
    }
  }

  @Override
  protected void decode(ChannelHandlerContext ctx, ByteBuf in, List<Object> out) {
    if (!in.isReadable()) {
      return;
    }

    ByteBuf decoded = in;

    if (this.encryptionContext.isEstablished()) {
      decoded = Unpooled.wrappedBuffer(this.encryptionContext.decrypt(in));
    }

    try {
      ProxyPacket packet = PacketPool.getInstance().getPacket(decoded);

      if (packet == null) {
        throw new CorruptedFrameException("Unknown ProxyPacket ID");
      }

      packet.decode(decoded);

      if (decoded.isReadable()
          && !(packet instanceof ForwardPacket)
          && !(packet instanceof DisconnectPacket)) {
        throw new CorruptedFrameException(
            "Trailing bytes after " + packet.getClass().getSimpleName());
      }

      out.add(packet);
    } finally {
      if (decoded != in) {
        decoded.release();
      }
    }
  }
}

