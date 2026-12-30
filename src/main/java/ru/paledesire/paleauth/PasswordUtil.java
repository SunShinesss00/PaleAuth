package ru.paledesire.paleauth;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;

public final class PasswordUtil {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int ITERATIONS = 210_000;
    private static final int KEY_LENGTH = 256;
    private static final int SALT_LENGTH = 16;

    private PasswordUtil() {}

    public static String newSalt() {
        byte[] salt = new byte[SALT_LENGTH];
        RANDOM.nextBytes(salt);
        return HexFormat.of().formatHex(salt);
    }

    public static String hash(String password, String saltHex) {
        PBEKeySpec spec = new PBEKeySpec(
                password.toCharArray(),
                HexFormat.of().parseHex(saltHex),
                ITERATIONS,
                KEY_LENGTH
        );

        try {
            byte[] result = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec)
                    .getEncoded();
            return HexFormat.of().formatHex(result);
        } catch (Exception exception) {
            throw new IllegalStateException("Не удалось обработать пароль.", exception);
        } finally {
            spec.clearPassword();
        }
    }

    public static boolean verify(String password, String saltHex, String expectedHash) {
        byte[] actual = HexFormat.of().parseHex(hash(password, saltHex));
        byte[] expected = HexFormat.of().parseHex(expectedHash);
        return MessageDigest.isEqual(actual, expected);
    }
}
