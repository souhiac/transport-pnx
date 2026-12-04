package souhi.transport.pnx;

import java.security.SecureRandom;
import java.util.HexFormat;
import org.powernukkitx.plugin.PluginBase;

final class TransportConfig {
    final String secretKey;
    final String bindAddress;
    final int port;
    final int maxFrameBytes;
    final int handshakeTimeoutSeconds;
    final boolean tcpNoDelay;
    final boolean allowUnsignedProxyLogin;
    final boolean disableNativeNetwork;

    private TransportConfig(PluginBase plugin) {
        var config = plugin.getConfig();
        String key = config.getString("secret-key", "").trim();
        if (key.isEmpty() || key.equalsIgnoreCase("change-me")) {
            byte[] secret = new byte[32];
            new SecureRandom().nextBytes(secret);
            key = HexFormat.of().formatHex(secret);
            config.set("secret-key", key);
            plugin.saveConfig();
            plugin.getLogger().info("Generated a 256-bit Transport secret. Copy it to transport-wd.");
        }
        this.secretKey = key;
        this.bindAddress = config.getString("bind-address", "0.0.0.0");
        this.port = Math.max(1, Math.min(65535, config.getInt("port", 19134)));
        this.maxFrameBytes = Math.max(1024, Math.min(2 * 1024 * 1024, config.getInt("max-frame-bytes", 2 * 1024 * 1024)));
        this.handshakeTimeoutSeconds = Math.max(1, Math.min(30, config.getInt("handshake-timeout-seconds", 5)));
        this.tcpNoDelay = config.getBoolean("tcp-no-delay", true);
        this.allowUnsignedProxyLogin = config.getBoolean("allow-unsigned-proxy-login", true);
        this.disableNativeNetwork = config.getBoolean("disable-native-network", true);
    }

    static TransportConfig load(PluginBase plugin) {
        plugin.saveDefaultConfig();
        return new TransportConfig(plugin);
    }
}

