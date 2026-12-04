package souhi.transport.pnx;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.util.AttributeKey;
import io.netty.util.ReferenceCountUtil;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicBoolean;
import org.cloudburstmc.protocol.bedrock.BedrockServerSession;
import org.cloudburstmc.protocol.bedrock.netty.BedrockPacketWrapper;
import org.cloudburstmc.protocol.bedrock.packet.BedrockPacket;
import org.cloudburstmc.protocol.bedrock.packet.NetworkSettingsPacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackClientResponsePacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePacksInfoPacket;
import org.cloudburstmc.protocol.bedrock.packet.ResourcePackStackPacket;
import org.cloudburstmc.protocol.bedrock.data.ResourcePackResponse;
import org.cloudburstmc.protocol.bedrock.netty.codec.packet.BedrockPacketCodec;
import org.powernukkitx.Server;
import org.powernukkitx.network.NetworkConstants;
import org.powernukkitx.network.process.NetworkState;
import org.powernukkitx.network.process.NetworkPacketHandler;
import org.powernukkitx.network.process.PlayerSessionHolder;
import org.cloudburstmc.protocol.common.PacketSignal;
import souhi.transport.pnx.protocol.LoginPacket;
import souhi.transport.pnx.security.EncryptionContext;

public final class TransportConnection {
    static final AttributeKey<TransportConnection> ATTRIBUTE = AttributeKey.valueOf("souhi.transport.pnx.connection");

    private final TransportPlugin plugin;
    private final TransportNetworkInterface network;
    private final TransportConfig config;
    private final Channel channel;
    private final EncryptionContext encryption;
    private final AtomicBoolean closed = new AtomicBoolean();
    private final AtomicBoolean sessionRegistered = new AtomicBoolean();
    private volatile InetSocketAddress forwardedAddress;
    private volatile BedrockServerSession session;
    private volatile PlayerSessionHolder holder;
    private volatile boolean ready;

    TransportConnection(TransportPlugin plugin, TransportNetworkInterface network, TransportConfig config, Channel channel) {
        this.plugin = plugin;
        this.network = network;
        this.config = config;
        this.channel = channel;
        this.encryption = new EncryptionContext(new souhi.transport.pnx.security.TransportHandshake(config.secretKey));
        channel.closeFuture().addListener(ignored -> this.close());
    }

    public EncryptionContext encryption() { return this.encryption; }
    InetSocketAddress forwardedAddress() { return this.forwardedAddress; }
    public int handshakeTimeoutSeconds() { return this.config.handshakeTimeoutSeconds; }
    public void logTransportEvent(String message) { this.plugin.getLogger().info(message); }
    public void logTransportError(String message, Throwable cause) { this.plugin.getLogger().error(message, cause); }

    public void beginLogin(LoginPacket login) {
        this.plugin.getLogger().info("Transport login received: player=" + login.getUsername()
            + " protocol=" + login.getProtocol() + " endpoint=" + login.getIp() + ":" + login.getPort());
        if (this.network.getState() == NetworkState.STARTING || this.network.getState() == NetworkState.STOPPING) {
            throw new IllegalStateException("PowerNukkitX is not accepting connections");
        }
        if (login.getProtocol() != NetworkConstants.CODEC.getProtocolVersion()) {
            throw new IllegalArgumentException("Unsupported Bedrock protocol " + login.getProtocol());
        }
        if (login.getXuid().isBlank() || login.getXuid().length() > 32) {
            throw new IllegalArgumentException("Invalid forwarded XUID");
        }
        if (login.getUsername().isBlank() || login.getUsername().length() > 32 || login.getUsername().chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Invalid forwarded username");
        }
        this.forwardedAddress = parseAddress(login.getIp(), login.getPort());
        if (this.network.isAddressBlocked(this.forwardedAddress)) {
            throw new IllegalArgumentException("Forwarded address is blocked");
        }
        this.registerSession();
        this.plugin.getLogger().info("Transport login validated for " + login.getUsername()
            + "; injecting PNX network settings and authenticated login.");
        org.cloudburstmc.protocol.bedrock.packet.RequestNetworkSettingsPacket requestSettings =
            new org.cloudburstmc.protocol.bedrock.packet.RequestNetworkSettingsPacket();
        requestSettings.setClientNetworkVersion(login.getProtocol());
        this.fireSyntheticPacket(requestSettings);
        BedrockServerSession current = this.session;
        if (current == null || current.getPacketHandler() == null) {
            throw new IllegalStateException("PNX did not create the transport session");
        }
        this.fireSyntheticPacket(ForwardedLoginFactory.create(login));
    }

    void attachSession(BedrockServerSession session) {
        this.session = session;
        Server server = this.plugin.getServer();
        PlayerSessionHolder holder = new PlayerSessionHolder(session, server.getSettings().networkSettings().rateLimitSettings());
        this.holder = holder;
        session.setPacketHandler(new NetworkPacketHandler(server, holder) {
            @Override
            public PacketSignal handlePacket(BedrockPacket packet) {
                return super.handlePacket(packet);
            }
        });
        this.registerSession();
        this.plugin.getLogger().info("Transport Bedrock session attached: peer=" + session.getPeer().getSocketAddress());
        session.getPeer().getChannel().pipeline().addBefore(
            org.cloudburstmc.protocol.bedrock.BedrockPeer.NAME,
            "transport-login-bridge",
            new LoginBootstrapHandler(this));
    }

    void acknowledgeResourcePacksDownloaded() {
        ResourcePackClientResponsePacket response = new ResourcePackClientResponsePacket();
        response.setResponse(ResourcePackResponse.DOWNLOADING_FINISHED);
        this.fireSyntheticPacket(response);
    }

    void completeResourcePackBootstrap() {
        PlayerSessionHolder current = this.holder;
        if (current == null || current.getPlayerInfo() == null || !this.channel.isActive()) {
            this.channel.close();
            return;
        }
        try {
            ResourcePackClientResponsePacket response = new ResourcePackClientResponsePacket();
            response.setResponse(ResourcePackResponse.RESOURCE_PACK_STACK_FINISHED);
            this.fireSyntheticPacket(response);
            this.ready = true;
            this.plugin.getLogger().info("Transport login bootstrap complete for "
                + this.forwardedAddress + "; forwarding client packets and server batches.");
        } catch (RuntimeException exception) {
            this.plugin.getLogger().error("Failed to finish PNX transport login", exception);
            this.channel.close();
        }
    }

    public void fireForwardedBatch(ByteBuf payload) {
        if (!this.ready || !this.channel.isActive()) {
            return;
        }
        var context = this.channel.pipeline().context(souhi.transport.pnx.codec.ProxyFrameCodec.NAME);
        if (context == null) {
            throw new IllegalStateException("Transport Bedrock bridge is missing");
        }
        context.fireChannelRead(org.cloudburstmc.protocol.bedrock.netty.BedrockBatchWrapper.newInstance(payload.retainedSlice(), null));
    }

    private void fireSyntheticPacket(org.cloudburstmc.protocol.bedrock.packet.BedrockPacket packet) {
        var context = this.channel.pipeline().context(BedrockPacketCodec.NAME);
        if (context == null) throw new IllegalStateException("PNX packet codec is missing");
        context.fireChannelRead(BedrockPacketWrapper.create(0, 0, 0, packet, null));
    }

    private static InetSocketAddress parseAddress(String ip, int port) {
        if (ip == null || ip.isBlank() || ip.length() > 64 || !ip.matches("[0-9a-fA-F:.]+")) {
            throw new IllegalArgumentException("Invalid forwarded IP address");
        }
        try {
            InetAddress address = InetAddress.getByName(ip);
            return new InetSocketAddress(address, port);
        } catch (Exception exception) {
            throw new IllegalArgumentException("Invalid forwarded IP address", exception);
        }
    }

    private void close() {
        if (!this.closed.compareAndSet(false, true)) return;
        this.unregisterSession();
    }

    private void registerSession() {
        InetSocketAddress address = this.forwardedAddress;
        BedrockServerSession current = this.session;
        if (address == null || current == null || !this.sessionRegistered.compareAndSet(false, true)) return;
        this.network.registerSession(address, current);
        if (this.network.getBotnetDetector() != null) this.network.getBotnetDetector().registerSession(address);
    }

    private void unregisterSession() {
        InetSocketAddress address = this.forwardedAddress;
        BedrockServerSession current = this.session;
        if (address == null || current == null || !this.sessionRegistered.compareAndSet(true, false)) return;
        this.network.unregisterSession(address, current);
        if (this.network.getBotnetDetector() != null) this.network.getBotnetDetector().unregisterSession(address);
    }

    private static final class LoginBootstrapHandler extends ChannelDuplexHandler {
        private final TransportConnection connection;

        private LoginBootstrapHandler(TransportConnection connection) { this.connection = connection; }

        @Override
        public void channelRead(ChannelHandlerContext context, Object message) throws Exception {
            context.fireChannelRead(message);
        }

        @Override
        public void write(ChannelHandlerContext context, Object message, ChannelPromise promise) throws Exception {
            if (message instanceof BedrockPacketWrapper wrapper) {
                if (wrapper.getPacket() instanceof NetworkSettingsPacket) {
                    ReferenceCountUtil.release(message);
                    promise.setSuccess();
                    return;
                }
                if (wrapper.getPacket() instanceof ResourcePacksInfoPacket) {
                    context.write(message, promise);
                    context.executor().execute(this.connection::acknowledgeResourcePacksDownloaded);
                    return;
                }
                if (wrapper.getPacket() instanceof ResourcePackStackPacket) {
                    context.write(message, promise);
                    context.executor().execute(this.connection::completeResourcePackBootstrap);
                    return;
                }
            }
            context.write(message, promise);
        }
    }
}
