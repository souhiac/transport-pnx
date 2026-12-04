package souhi.transport.pnx;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.Inflater;
import org.cloudburstmc.protocol.bedrock.data.auth.PlayerAuthenticationType;
import org.cloudburstmc.protocol.bedrock.packet.LoginPacket;
import org.cloudburstmc.protocol.bedrock.util.EncryptionUtils;
import org.jose4j.jws.AlgorithmIdentifiers;
import org.jose4j.jws.JsonWebSignature;
import org.jose4j.jwt.JwtClaims;

final class ForwardedLoginFactory {
    private static final int MAX_CLIENT_DATA_BYTES = 2 * 1024 * 1024;

    private ForwardedLoginFactory() {}

    static LoginPacket create(souhi.transport.pnx.protocol.LoginPacket forwarded) {
        try {
            Map<String, Object> clientClaims = readClientClaims(forwarded.getCompressedClientData());
            KeyPair identityKey = EncryptionUtils.createKeyPair();
            UUID identity = UUID.nameUUIDFromBytes(("souhi-transport:" + forwarded.getXuid()).getBytes(StandardCharsets.UTF_8));

            JwtClaims identityClaims = new JwtClaims();
            identityClaims.setIssuedAtToNow();
            identityClaims.setNotBeforeMinutesInThePast(1);
            identityClaims.setExpirationTimeMinutesInTheFuture(10);
            identityClaims.setClaim("extraData", Map.of(
                "displayName", forwarded.getUsername(),
                "identity", identity.toString(),
                "XUID", forwarded.getXuid()));
            identityClaims.setClaim("identityPublicKey", Base64.getEncoder().encodeToString(identityKey.getPublic().getEncoded()));

            JwtClaims clientJwtClaims = new JwtClaims();
            clientJwtClaims.setIssuedAtToNow();
            clientJwtClaims.setNotBeforeMinutesInThePast(1);
            clientJwtClaims.setExpirationTimeMinutesInTheFuture(10);
            for (Map.Entry<String, Object> claim : clientClaims.entrySet()) {
                clientJwtClaims.setClaim(claim.getKey(), claim.getValue());
            }

            LoginPacket login = new LoginPacket();
            login.setClientNetworkVersion(forwarded.getProtocol());
            login.setAuthenticationType(PlayerAuthenticationType.SELF_SIGNED);
            login.setChain(List.of(sign(identityClaims, identityKey)));
            login.setClientJwt(sign(clientJwtClaims, identityKey));
            return login;
        } catch (Exception exception) {
            throw new IllegalArgumentException("Unable to construct the PNX login from trusted proxy metadata", exception);
        }
    }

    private static String sign(JwtClaims claims, KeyPair keyPair) throws Exception {
        JsonWebSignature signature = new JsonWebSignature();
        signature.setPayload(claims.toJson());
        signature.setKey(keyPair.getPrivate());
        signature.setAlgorithmHeaderValue(AlgorithmIdentifiers.ECDSA_USING_P384_CURVE_AND_SHA384);
        return signature.getCompactSerialization();
    }

    private static Map<String, Object> readClientClaims(byte[] compressed) throws Exception {
        Inflater inflater = new Inflater(false);
        try {
            inflater.setInput(compressed);
            ByteArrayOutputStream output = new ByteArrayOutputStream(Math.min(compressed.length * 2, MAX_CLIENT_DATA_BYTES));
            byte[] buffer = new byte[4096];
            while (!inflater.finished()) {
                int count = inflater.inflate(buffer);
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break;
                    throw new IllegalArgumentException("Invalid compressed client data");
                }
                if (output.size() + count > MAX_CLIENT_DATA_BYTES) throw new IllegalArgumentException("Client data is too large");
                output.write(buffer, 0, count);
            }
            if (!inflater.finished()) throw new IllegalArgumentException("Truncated compressed client data");
            JsonObject json = JsonParser.parseString(output.toString(StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String, Object> claims = new LinkedHashMap<>();
            json.entrySet().forEach(entry -> claims.put(entry.getKey(), toJava(entry.getValue())));
            if (!(claims.get("ClientRandomId") instanceof Long)) throw new IllegalArgumentException("Client data is missing ClientRandomId");
            return claims;
        } finally {
            inflater.end();
        }
    }

    private static Object toJava(JsonElement value) {
        if (value.isJsonNull()) return null;
        if (value.isJsonObject()) {
            Map<String, Object> result = new LinkedHashMap<>();
            value.getAsJsonObject().entrySet().forEach(entry -> result.put(entry.getKey(), toJava(entry.getValue())));
            return result;
        }
        if (value.isJsonArray()) {
            List<Object> result = new ArrayList<>();
            value.getAsJsonArray().forEach(element -> result.add(toJava(element)));
            return result;
        }
        var primitive = value.getAsJsonPrimitive();
        if (primitive.isBoolean()) return primitive.getAsBoolean();
        if (primitive.isNumber()) {
            BigDecimal number = primitive.getAsBigDecimal();
            try { return number.longValueExact(); }
            catch (ArithmeticException ignored) { return number.doubleValue(); }
        }
        return primitive.getAsString();
    }
}
