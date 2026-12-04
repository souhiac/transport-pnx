package souhi.transport.pnx.security;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class SessionKeyDeriver {
  public SessionKeys derive(String secret, byte[] clientNonce, byte[] serverNonce) {
    byte[] sessionKey =
        hkdf(
            secret.getBytes(StandardCharsets.UTF_8),
            concat(clientNonce, serverNonce),
            "Transport/session/v2".getBytes(StandardCharsets.UTF_8));

    return new SessionKeys(
        deriveDirection(sessionKey, "Transport/c2s/v2"),
        deriveDirection(sessionKey, "Transport/s2c/v2"));
  }

  private byte[] deriveDirection(byte[] sessionKey, String info) {
    return hkdf(sessionKey, new byte[32], info.getBytes(StandardCharsets.UTF_8));
  }

  private byte[] hkdf(byte[] ikm, byte[] salt, byte[] info) {
    byte[] prk = hmac(salt, ikm);
    return hmac(prk, concat(info, new byte[] {1}));
  }

  private byte[] hmac(byte[] key, byte[] value) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(key, "HmacSHA256"));
      return mac.doFinal(value);
    } catch (Exception exception) {
      throw new IllegalStateException("Unable to derive Transport session key", exception);
    }
  }

  private byte[] concat(byte[]... values) {
    int length = Arrays.stream(values).mapToInt(value -> value.length).sum();
    byte[] result = new byte[length];
    int offset = 0;

    for (byte[] value : values) {
      System.arraycopy(value, 0, result, offset, value.length);
      offset += value.length;
    }

    return result;
  }
}

