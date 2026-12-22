package com.bluephoenixstudios.bobsbunnycarrotcity.model;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.CRC32;

/** V1: exact biome, six ordered platform/enemy/item triples, and a corruption check.
 * The model adapter additionally admits only supported editor enum values.
 * CRC32 detects accidental corruption; it is not an authenticity/security signature.
 */
public final class StudioLevelCodec {
    public static final int SEGMENTS = 6;
    public static final int MAX_LENGTH = 1024;
    private static final String VERSION = "CCS1";

    private StudioLevelCodec() {}

    private static boolean token(String value, boolean nullable) {
        return value != null && ((nullable && value.equals("-")) ||
                value.matches("[A-Z][A-Z0-9_]{0,47}"));
    }

    public static String encode(String biome, String[][] segments) {
        if (!token(biome, false) || segments == null || segments.length != SEGMENTS)
            throw new IllegalArgumentException("Invalid biome or segment count");
        StringBuilder body = new StringBuilder(VERSION).append('.').append(biome);
        for (String[] segment : segments) {
            if (segment == null || segment.length != 3 || !token(segment[0], false) ||
                    !token(segment[1], true) || !token(segment[2], true))
                throw new IllegalArgumentException("Invalid segment");
            body.append('.').append(segment[0]).append(',').append(segment[1]).append(',').append(segment[2]);
        }
        return body + "." + checksum(body.toString());
    }

    /** Returns a newly allocated matrix: row 0 contains biome, rows 1–6 are triples. */
    public static String[][] decode(String code) {
        if (code == null || code.length() > MAX_LENGTH) throw new IllegalArgumentException("Invalid code length");
        String[] fields = code.split("\\.", -1);
        if (fields.length != SEGMENTS + 3 || !VERSION.equals(fields[0]))
            throw new IllegalArgumentException("Unsupported code version or incomplete level");
        String[][] segments = new String[SEGMENTS][];
        for (int i = 0; i < SEGMENTS; i++) segments[i] = fields[i + 2].split(",", -1);
        // Canonical re-encoding also validates tokens and checks the entire checksum.
        if (!encode(fields[1], segments).equals(code))
            throw new IllegalArgumentException("Code is corrupt or not canonical");
        String[][] result = new String[SEGMENTS + 1][];
        result[0] = new String[]{fields[1]};
        System.arraycopy(segments, 0, result, 1, SEGMENTS);
        return result;
    }

    private static String checksum(String body) {
        CRC32 crc = new CRC32();
        crc.update(body.getBytes(StandardCharsets.US_ASCII));
        return String.format(Locale.ROOT, "%08X", crc.getValue());
    }
}
