package com.example.evm.core;

import java.nio.charset.StandardCharsets;

import org.web3j.utils.Numeric;

/**
 * Appends Base Builder Code attribution to transaction calldata following the
 * ERC-8021 specification.
 *
 * <p>The suffix is the ASCII bytes of the builder code, one length byte, the
 * schema id {@code 0x00} and the 16-byte ERC-8021 marker. Solidity functions
 * ignore trailing calldata, so the encoded call remains valid after the suffix
 * is appended.
 */
public final class Erc8021Attribution {

    /**
     * Marker that closes an ERC-8021 suffix: the value {@code 0x8021} repeated
     * eight times.
     */
    public static final String MARKER = "80218021802180218021802180218021";

    private static final byte SCHEMA_ID = 0x00;

    private static final int MAX_CODE_LENGTH = 0xFF;

    private Erc8021Attribution() {
    }

    /**
     * Returns {@code calldata} with the ERC-8021 suffix for {@code builderCode}.
     * A {@code null} or blank builder code returns the calldata unchanged.
     * @param calldata ABI-encoded calldata, with or without a {@code 0x} prefix
     * @param builderCode builder code attributed to the transaction
     * @return the attributed calldata as a {@code 0x}-prefixed hex string
     * @throws IllegalArgumentException when the builder code is not printable
     * ASCII or is longer than 255 bytes
     */
    public static String append(String calldata, String builderCode) {
        if (calldata == null) {
            throw new IllegalArgumentException("calldata must not be null");
        }
        String code = (builderCode != null) ? builderCode.trim() : "";
        if (code.isEmpty()) {
            return calldata;
        }
        byte[] codeBytes = encodeCode(code);
        byte[] payload = Numeric.hexStringToByteArray(calldata);
        byte[] marker = Numeric.hexStringToByteArray(MARKER);
        byte[] attributed = new byte[payload.length + codeBytes.length + 2 + marker.length];
        System.arraycopy(payload, 0, attributed, 0, payload.length);
        int offset = payload.length;
        System.arraycopy(codeBytes, 0, attributed, offset, codeBytes.length);
        offset += codeBytes.length;
        attributed[offset++] = (byte) codeBytes.length;
        attributed[offset++] = SCHEMA_ID;
        System.arraycopy(marker, 0, attributed, offset, marker.length);
        return Numeric.toHexString(attributed);
    }

    private static byte[] encodeCode(String code) {
        for (int i = 0; i < code.length(); i++) {
            char character = code.charAt(i);
            if (character < 0x20 || character > 0x7E) {
                throw new IllegalArgumentException(
                        "Builder code must contain printable ASCII characters only");
            }
        }
        byte[] bytes = code.getBytes(StandardCharsets.US_ASCII);
        if (bytes.length > MAX_CODE_LENGTH) {
            throw new IllegalArgumentException("Builder code must be at most %d bytes long"
                    .formatted(MAX_CODE_LENGTH));
        }
        return bytes;
    }
}
