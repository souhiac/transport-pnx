package souhi.transport.pnx;

import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.channel.group.ChannelGroup;
import io.netty.channel.group.DefaultChannelGroup;
import io.netty.util.concurrent.GlobalEventExecutor;
import java.net.InetSocketAddress;

final class TransportTcpServer {
    private final TransportPlugin plugin;
    private final TransportNetworkInterface network;
    private final TransportConfig config;
    private final ChannelGroup channels = new DefaultChannelGroup(GlobalEventExecutor.INSTANCE);
    private EventLoopGroup bossGroup;
    private EventLoopGroup workerGroup;
    private Channel listener;

    TransportTcpServer(TransportPlugin plugin, TransportNetworkInterface network, TransportConfig config) {
        this.plugin = plugin;
        this.network = network;
        this.config = config;
    }

    synchronized void start() {
        if (this.listener != null) return;
        this.bossGroup = new NioEventLoopGroup(1);
        this.workerGroup = new NioEventLoopGroup();
        try {
            this.listener = new ServerBootstrap()
                .group(this.bossGroup, this.workerGroup)
                .channel(NioServerSocketChannel.class)
                .option(ChannelOption.SO_BACKLOG, 128)
                .childOption(ChannelOption.TCP_NODELAY, this.config.tcpNoDelay)
                .childHandler(new TransportChannelInitializer(this.plugin, this.network, this.config, this.channels))
                .bind(new InetSocketAddress(this.config.bindAddress, this.config.port))
                .syncUninterruptibly()
                .channel();
            this.plugin.getLogger().info("Souhi Transport listening on TCP " + this.config.bindAddress + ":" + this.config.port);
        } catch (RuntimeException exception) {
            this.shutdown();
            throw exception;
        }
    }

    synchronized void shutdown() {
        this.channels.close().awaitUninterruptibly();
        if (this.listener != null) {
            this.listener.close().awaitUninterruptibly();
            this.listener = null;
        }
        if (this.bossGroup != null) {
            this.bossGroup.shutdownGracefully().awaitUninterruptibly();
            this.bossGroup = null;
        }
        if (this.workerGroup != null) {
            this.workerGroup.shutdownGracefully().awaitUninterruptibly();
            this.workerGroup = null;
        }
    }
}
