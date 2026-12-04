package souhi.transport.pnx.security;

import io.netty.buffer.ByteBuf;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class TransportCipher {
  private static final byte FRAME_MAGIC = 0x7e;
  private static final byte[] FRAME_AAD = "Transport/frame/v2".getBytes(StandardCharsets.UTF_8);
  private static final byte[] CLIENT_PREFIX = "TRC2".getBytes(StandardCharsets.US_ASCII);
  private static final byte[] SERVER_PREFIX = "TRS2".getBytes(StandardCharsets.US_ASCII);

  private final byte[] key;
  private final int direction;

  public TransportCipher(byte[] key, int direction) {
    this.key = key;
    this.direction = direction;
  }

  public byte[] encrypt(byte[] plaintext, long sequence) {
    try {
      byte[] sequenceBytes = sequenceBytes(sequence);
      Cipher cipher = createCipher(Cipher.ENCRYPT_MODE, nonce(sequenceBytes));
      cipher.updateAAD(aad(sequenceBytes));
      return concat(
          new byte[] {FRAME_MAGIC, (byte) this.direction},
          sequenceBytes,
          cipher.doFinal(plaintext));
    } catch (GeneralSecurityException exception) {
      throw new IllegalStateException("Unable to encrypt Transport frame", exception);
    }
  }

  public byte[] decrypt(ByteBuf frame, long expectedSequence) {
    if (frame.readableBytes() < 26
        || frame.readUnsignedByte() != (FRAME_MAGIC & 0xff)
        || frame.readUnsignedByte() != this.direction) {
      throw new IllegalArgumentException("Invalid encrypted Transport frame");
    }

    long sequence = frame.readLong();

    if (sequence != expectedSequence) {
      throw new IllegalArgumentException("Unexpected Transport frame sequence");
    }

    byte[] ciphertext = new byte[frame.readableBytes()];
    frame.readBytes(ciphertext);
    byte[] sequenceBytes = sequenceBytes(sequence);
    try {
      Cipher cipher = createCipher(Cipher.DECRYPT_MODE, nonce(sequenceBytes));
      cipher.updateAAD(aad(sequenceBytes));
      return cipher.doFinal(ciphertext);
    } catch (GeneralSecurityException exception) {
      throw new IllegalArgumentException("Transport frame authentication failed", exception);
    }
  }

  private Cipher createCipher(int mode, byte[] nonce) throws GeneralSecurityException {
    Cipher cipher = Cipher.getInstance("ChaCha20-Poly1305");
    cipher.init(mode, new SecretKeySpec(this.key, "ChaCha20"), new IvParameterSpec(nonce));
    return cipher;
  }

  private byte[] aad(byte[] sequenceBytes) {
    return concat(FRAME_AAD, new byte[] {(byte) this.direction}, sequenceBytes);
  }

  private byte[] nonce(byte[] sequenceBytes) {
    return concat(
        this.direction == EncryptionContext.CLIENT_TO_SERVER ? CLIENT_PREFIX : SERVER_PREFIX,
        sequenceBytes);
  }

  private byte[] sequenceBytes(long sequence) {
    return ByteBuffer.allocate(8).putLong(sequence).array();
  }

  private byte[] concat(byte[]... values) {
    int length = 0;

    for (byte[] value : values) length += value.length;
    byte[] result = new byte[length];
    int offset = 0;

    for (byte[] value : values) {
      System.arraycopy(value, 0, result, offset, value.length);
      offset += value.length;
    }

    return result;
  }
}

