package souhi.transport.pnx;

import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.network.NetworkRegisterEvent;
import org.powernukkitx.network.Network;
import org.powernukkitx.network.NetworkInterface;
import org.powernukkitx.network.process.auth.ProxyAuthProvider;
import org.powernukkitx.plugin.PluginBase;

public final class TransportPlugin extends PluginBase {
    private TransportConfig config;
    private ProxyAuthProvider previousAuthProvider;
    private ProxyAuthBridge authBridge;
    private TransportNetworkInterface transportNetwork;

    @Override
    public void onEnable() {
        this.config = TransportConfig.load(this);
        this.previousAuthProvider = this.getServer().getProxyAuthProvider();
        if (this.config.allowUnsignedProxyLogin) {
            this.authBridge = new ProxyAuthBridge(this.previousAuthProvider);
            this.getServer().setProxyAuthProvider(this.authBridge);
        }
        this.getServer().getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onNetworkRegister(NetworkRegisterEvent event) {
                NetworkInterface original = event.getNetworkInterface();
                if (!(original instanceof Network network)) {
                    getLogger().critical("PNX registered an unsupported network implementation: " + original.getClass().getName());
                    return;
                }
                transportNetwork = new TransportNetworkInterface(network, TransportPlugin.this, config);
                event.setNetworkInterface(transportNetwork);
                if (config.disableNativeNetwork) {
                    network.shutdown();
                } else {
                    getLogger().warning("Native PNX networking remains enabled; proxy auth policy applies server-wide. Restrict backend access to Waterdog.");
                }
                transportNetwork.start();
            }
        }, this);
        this.getLogger().info("PowerNukkitX transport plugin enabled; waiting for network registration.");
    }

    @Override
    public void onDisable() {
        if (this.transportNetwork != null) {
            this.transportNetwork.shutdown();
        }
        if (this.authBridge != null && this.getServer().getProxyAuthProvider() == this.authBridge) {
            this.getServer().setProxyAuthProvider(this.previousAuthProvider);
        }
    }

}

