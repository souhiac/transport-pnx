package souhi.transport.pnx.protocol;

public final class ProxyProtocolInfo {
  public static final int PROTOCOL_VERSION = 2;
  public static final int CAPABILITY_ENCRYPTION = 1;

  public static final int LOGIN_PACKET = 0x01;
  public static final int DISCONNECT_PACKET = 0x02;
  public static final int FORWARD_PACKET = 0x03;
  public static final int HANDSHAKE_PACKET = 0x04;
  public static final int LATENCY_PACKET = 0x05;
  public static final int HANDSHAKE_RESPONSE_PACKET = 0x08;
  public static final int MAX_FRAME_LENGTH = 2 * 1024 * 1024;

  private ProxyProtocolInfo() {
    // Constants class
  }
}

