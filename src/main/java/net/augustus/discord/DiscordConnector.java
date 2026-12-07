package net.augustus.discord;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class DiscordConnector {

    private final byte[] key;

    public DiscordConnector(String connect) {
        this.key = connect.getBytes(StandardCharsets.UTF_8);
    }

    public String mix(String connect) {
        byte[] data = xor(connect.getBytes(StandardCharsets.UTF_8));
        reverse(data);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }

    public String unmix(String connect) {
        byte[] data = Base64.getUrlDecoder().decode(connect);
        reverse(data);
        return new String(xor(data), StandardCharsets.UTF_8);
    }

    private byte[] xor(byte[] data) {
        byte[] out = new byte[data.length];
        for (int i = 0; i < data.length; i++) {
            out[i] = (byte) (data[i] ^ key[i % key.length]);
        }
        return out;
    }

    private void reverse(byte[] a) {
        for (int i = 0, j = a.length - 1; i < j; i++, j--) {
            byte t = a[i];
            a[i] = a[j];
            a[j] = t;
        }
    }
}