package souhi.transport.pnx;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.cloudburstmc.protocol.bedrock.BedrockPong;
import org.cloudburstmc.protocol.bedrock.BedrockServerSession;
import org.jetbrains.annotations.Nullable;
import org.powernukkitx.Player;
import org.powernukkitx.Server;
import org.powernukkitx.network.NetworkInterface;
import org.powernukkitx.network.process.NetworkState;
import org.powernukkitx.network.security.BotnetDetector;
import oshi.hardware.NetworkIF;

final class TransportNetworkInterface implements NetworkInterface {
    private final NetworkInterface delegate;
    private final TransportTcpServer tcpServer;
    private final Map<InetSocketAddress, BedrockServerSession> sessions = new ConcurrentHashMap<>();
    private volatile BedrockPong fallbackPong = new BedrockPong();

    TransportNetworkInterface(NetworkInterface delegate, TransportPlugin plugin, TransportConfig config) {
        this.delegate = delegate;
        this.tcpServer = new TransportTcpServer(plugin, this, config);
    }

    void start() { this.tcpServer.start(); }
    void registerSession(InetSocketAddress address, BedrockServerSession session) { this.sessions.put(address, session); }
    void unregisterSession(InetSocketAddress address, BedrockServerSession session) { this.sessions.remove(address, session); }

    @Override public NetworkState getState() { return this.delegate.getState(); }
    @Override public void setState(NetworkState state) { this.delegate.setState(state); }
    @Override public void shutdown() { this.tcpServer.shutdown(); this.delegate.shutdown(); }
    @Override public double getUpload() { return this.delegate.getUpload(); }
    @Override public double getDownload() { return this.delegate.getDownload(); }
    @Override public void resetStatistics() { this.delegate.resetStatistics(); }
    @Override public void process() { this.delegate.process(); }
    @Override public void processInterfaces() { this.delegate.processInterfaces(); }
    @Override public Server getServer() { return this.delegate.getServer(); }
    @Override public @Nullable List<NetworkIF> getHardWareNetworkInterfaces() { return this.delegate.getHardWareNetworkInterfaces(); }
    @Override public BedrockServerSession getSession(InetSocketAddress address) {
        BedrockServerSession session = this.sessions.get(address);
        return session != null ? session : this.delegate.getSession(address);
    }
    @Override public void replaceSessionAddress(InetSocketAddress oldAddress, InetSocketAddress newAddress, BedrockServerSession newSession) {
        BedrockServerSession current = this.sessions.remove(oldAddress);
        if (current != null) this.sessions.put(newAddress, newSession);
        else this.delegate.replaceSessionAddress(oldAddress, newAddress, newSession);
    }
    @Override public void onSessionDisconnect(InetSocketAddress address) {
        this.sessions.remove(address);
        this.delegate.onSessionDisconnect(address);
    }
    @Override public int getNetworkLatency(Player player) { return this.delegate.getNetworkLatency(player); }
    @Override public void blockAddress(InetAddress address) { this.delegate.blockAddress(address); }
    @Override public void blockAddress(InetAddress address, int timeout) { this.delegate.blockAddress(address, timeout); }
    @Override public void unblockAddress(InetAddress address) { this.delegate.unblockAddress(address); }
    @Override public boolean isAddressBlocked(InetSocketAddress address) { return this.delegate.isAddressBlocked(address); }
    @Override public BedrockPong getPong() {
        BedrockPong pong = this.delegate.getPong();
        return pong != null ? pong : this.fallbackPong;
    }
    @Override public void updatePong(BedrockPong pong) {
        if (pong != null) {
            this.fallbackPong = pong;
            this.delegate.updatePong(pong);
        }
    }
    @Override public BotnetDetector getBotnetDetector() { return this.delegate.getBotnetDetector(); }
}

