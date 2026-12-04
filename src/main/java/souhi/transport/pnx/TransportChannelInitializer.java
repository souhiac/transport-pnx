package souhi.transport.pnx;

import io.netty.channel.Channel;
import io.netty.channel.group.ChannelGroup;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.handler.codec.LengthFieldPrepender;
import org.cloudburstmc.protocol.bedrock.BedrockPeer;
import org.cloudburstmc.protocol.bedrock.PacketDirection;
import org.cloudburstmc.protocol.bedrock.data.PacketCompressionAlgorithm;
import org.cloudburstmc.protocol.bedrock.netty.codec.compression.CompressionCodec;
import org.cloudburstmc.protocol.bedrock.netty.codec.packet.BedrockPacketCodec;
import org.cloudburstmc.protocol.bedrock.netty.codec.packet.BedrockPacketCodec_v3;
import org.cloudburstmc.protocol.bedrock.netty.initializer.BedrockChannelInitializer;
import org.cloudburstmc.protocol.bedrock.netty.initializer.BedrockServerInitializer;
import org.powernukkitx.network.NetworkConstants;
import org.powernukkitx.network.process.BadPacketHandler;
import souhi.transport.pnx.codec.ProxyFrameCodec;
import souhi.transport.pnx.codec.ProxyPacketCodec;

final class TransportChannelInitializer extends BedrockServerInitializer {
    private final TransportPlugin plugin;
    private final TransportNetworkInterface network;
    private final TransportConfig config;
    private final ChannelGroup channels;
    private final int codecVersion = NetworkConstants.CODEC.getRaknetProtocolVersion();

    TransportChannelInitializer(TransportPlugin plugin, TransportNetworkInterface network, TransportConfig config, ChannelGroup channels) {
        this.plugin = plugin;
        this.network = network;
        this.config = config;
        this.channels = channels;
    }

    @Override
    protected void preInitChannel(Channel channel) {
        // PacketDirection describes the direction of packets written by this channel.
        // This is a server-side connection, so inbound client packets are SERVER-bound.
        channel.attr(PacketDirection.ATTRIBUTE).set(PacketDirection.CLIENT_BOUND);
        this.channels.add(channel);
        TransportConnection connection = new TransportConnection(this.plugin, this.network, this.config, channel);
        channel.attr(TransportConnection.ATTRIBUTE).set(connection);
        channel.pipeline()
            .addLast("transport-frame-decoder", new LengthFieldBasedFrameDecoder(this.config.maxFrameBytes + 4, 0, 4, 0, 4))
            .addLast("transport-frame-encoder", new LengthFieldPrepender(4))
            .addLast(ProxyPacketCodec.NAME, new ProxyPacketCodec(connection.encryption(), this.config.maxFrameBytes))
            .addLast(ProxyFrameCodec.NAME, new ProxyFrameCodec(connection))
            .addLast(CompressionCodec.NAME, new CompressionCodec(
                BedrockChannelInitializer.getCompression(PacketCompressionAlgorithm.ZLIB, this.codecVersion, true), true));
    }

    @Override
    protected void initPacketCodec(Channel channel) {
        BedrockPacketCodec_v3 packetCodec = new BedrockPacketCodec_v3(false);
        packetCodec.setCodec(NetworkConstants.CODEC);
        channel.pipeline().addLast(BedrockPacketCodec.NAME, packetCodec);
    }

    @Override
    protected BedrockPeer createPeer(Channel channel) {
        TransportConnection connection = channel.attr(TransportConnection.ATTRIBUTE).get();
        return new BedrockPeer(channel, this::createSession) {
            @Override
            public int getRakVersion() {
                return TransportChannelInitializer.this.codecVersion;
            }

            @Override
            public java.net.SocketAddress getSocketAddress() {
                return connection.forwardedAddress() != null ? connection.forwardedAddress() : super.getSocketAddress();
            }
        };
    }

    @Override
    protected void initSession(org.cloudburstmc.protocol.bedrock.BedrockServerSession session) {
        session.setCodec(NetworkConstants.CODEC);
        session.getPeer().getChannel().pipeline().addAfter(
            BedrockPacketCodec.NAME, "transport-bad-packet-handler", new BadPacketHandler(session));
        TransportConnection connection = session.getPeer().getChannel().attr(TransportConnection.ATTRIBUTE).get();
        connection.attachSession(session);
    }

}
