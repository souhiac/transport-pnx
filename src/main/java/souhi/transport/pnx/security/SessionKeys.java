package souhi.transport.pnx.security;

public record SessionKeys(byte[] clientToServer, byte[] serverToClient) {}

