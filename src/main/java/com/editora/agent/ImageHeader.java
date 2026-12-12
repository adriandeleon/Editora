package com.editora.agent;

/**
 * A picture's width and height from its header, without decoding it (PNG, GIF, JPEG, BMP and WebP): a thumbnail's box
 * is sized before the picture is decoded, so the transcript does not jump when it lands. Pure.
 */
final class ImageHeader {

    private ImageHeader() {}

    /** {@code {width, height}} of the picture in {@code b}; {@code {0, 0}} when its header is not one of these. */
    static int[] size(byte[] b) {
        try {
            if (b.length >= 24 && u8(b, 0) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
                return dims(be32(b, 16), be32(b, 20));
            }
            if (b.length >= 10 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F') {
                return dims(le16(b, 6), le16(b, 8));
            }
            if (b.length >= 26 && b[0] == 'B' && b[1] == 'M') {
                return dims(le32(b, 18), Math.abs(le32(b, 22)));
            }
            if (b.length >= 30 && b[0] == 'R' && b[1] == 'I' && b[8] == 'W' && b[9] == 'E' && b[12] == 'V') {
                return webp(b);
            }
            if (b.length >= 4 && u8(b, 0) == 0xFF && u8(b, 1) == 0xD8) {
                return jpeg(b);
            }
        } catch (IndexOutOfBoundsException e) {
            // a header cut short: not known
        }
        return new int[] {0, 0};
    }

    private static int[] jpeg(byte[] b) {
        int i = 2;
        while (i + 9 < b.length) {
            if (u8(b, i) != 0xFF) {
                i++;
                continue;
            }
            int marker = u8(b, i + 1);
            if (marker == 0xFF) {
                i++;
                continue;
            }
            if (marker == 0xD8 || marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) {
                i += 2;
                continue;
            }
            int length = be16(b, i + 2);
            boolean frame = marker >= 0xC0 && marker <= 0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC;
            if (frame) {
                return dims(be16(b, i + 7), be16(b, i + 5));
            }
            if (length < 2) {
                break;
            }
            i += 2 + length;
        }
        return new int[] {0, 0};
    }

    private static int[] webp(byte[] b) {
        String chunk = new String(b, 12, 4, java.nio.charset.StandardCharsets.US_ASCII);
        return switch (chunk) {
            case "VP8X" ->
                dims(
                        1 + (u8(b, 24) | u8(b, 25) << 8 | u8(b, 26) << 16),
                        1 + (u8(b, 27) | u8(b, 28) << 8 | u8(b, 29) << 16));
            case "VP8L" -> {
                int bits = u8(b, 21) | u8(b, 22) << 8 | u8(b, 23) << 16 | u8(b, 24) << 24;
                yield dims(1 + (bits & 0x3FFF), 1 + ((bits >>> 14) & 0x3FFF));
            }
            case "VP8 " -> dims(le16(b, 26) & 0x3FFF, le16(b, 28) & 0x3FFF);
            default -> new int[] {0, 0};
        };
    }

    private static int[] dims(long w, long h) {
        if (w <= 0 || h <= 0 || w > 1_000_000 || h > 1_000_000) {
            return new int[] {0, 0};
        }
        return new int[] {(int) w, (int) h};
    }

    private static int u8(byte[] b, int i) {
        return b[i] & 0xFF;
    }

    private static int be16(byte[] b, int i) {
        return u8(b, i) << 8 | u8(b, i + 1);
    }

    private static long be32(byte[] b, int i) {
        return (long) u8(b, i) << 24 | u8(b, i + 1) << 16 | u8(b, i + 2) << 8 | u8(b, i + 3);
    }

    private static int le16(byte[] b, int i) {
        return u8(b, i) | u8(b, i + 1) << 8;
    }

    private static int le32(byte[] b, int i) {
        return u8(b, i) | u8(b, i + 1) << 8 | u8(b, i + 2) << 16 | u8(b, i + 3) << 24;
    }
}
