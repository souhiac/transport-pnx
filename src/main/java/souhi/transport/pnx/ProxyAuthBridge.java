package souhi.transport.pnx;

import org.powernukkitx.network.process.auth.ClientChainData;
import org.powernukkitx.network.process.auth.ProxyAuthProvider;
import org.jetbrains.annotations.Nullable;

final class ProxyAuthBridge implements ProxyAuthProvider {
    private final @Nullable ProxyAuthProvider previous;

    ProxyAuthBridge(@Nullable ProxyAuthProvider previous) {
        this.previous = previous;
    }

    @Override
    public boolean isUnsignedLoginAllowed() {
        return true;
    }

    @Override
    public String getXuid(ClientChainData chainData, String fallback) {
        return this.previous == null ? fallback : this.previous.getXuid(chainData, fallback);
    }
}

