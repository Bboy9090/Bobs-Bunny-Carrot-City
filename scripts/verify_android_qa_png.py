#!/usr/bin/env python3
"""Independently reject invalid/blank Android QA PNGs (stdlib only).

This verifies the stored image's actual decoded pixels, not merely a filename,
file size, or instrumentation test success flag.
"""
from __future__ import annotations

import argparse
import struct
import sys
import zlib
from pathlib import Path

SIGNATURE = b"\x89PNG\r\n\x1a\n"


def verify(path: Path, expected_width: int, expected_height: int) -> int:
    if expected_width <= 0 or expected_height <= 0 or expected_width * expected_height > 10_000_000:
        raise ValueError("Invalid required viewport")
    image = path.read_bytes()
    if not image.startswith(SIGNATURE):
        raise ValueError("Not a PNG")
    offset = len(SIGNATURE)
    idat = []
    header = None
    seen_end = False
    while offset + 12 <= len(image):
        length = int.from_bytes(image[offset:offset + 4], "big")
        kind = image[offset + 4:offset + 8]
        end = offset + 12 + length
        if length > 64 * 1024 * 1024 or end > len(image):
            raise ValueError("PNG chunk truncated or too large")
        payload = image[offset + 8:offset + 8 + length]
        actual_crc = int.from_bytes(image[offset + 8 + length:end], "big")
        crc = zlib.crc32(payload, zlib.crc32(kind)) & 0xFFFFFFFF
        if crc != actual_crc:
            raise ValueError("PNG CRC mismatch")
        if header is None and kind != b"IHDR":
            raise ValueError("IHDR must be first")
        if kind == b"IHDR":
            if header is not None or length != 13:
                raise ValueError("Duplicate/malformed IHDR")
            header = struct.unpack(">IIBBBBB", payload)
        elif kind == b"IDAT":
            idat.append(payload)
        elif kind == b"IEND":
            if length != 0:
                raise ValueError("Malformed IEND")
            seen_end = True
            offset = end
            break
        offset = end
    if not header or not seen_end or offset != len(image) or not idat:
        raise ValueError("Missing PNG structure or trailing junk")
    width, height, bits, color, compression, filtering, interlace = header
    if (width, height) != (expected_width, expected_height):
        raise ValueError(f"Unexpected image size {width}x{height} vs {expected_width}x{expected_height}")
    if bits != 8 or color not in (2, 6) or (compression, filtering, interlace) != (0, 0, 0):
        raise ValueError(f"Unsupported pixel encoding bit={bits}, color={color}, interlace={interlace}")
    bpp = 3 if color == 2 else 4
    stride = width * bpp
    expected = (stride + 1) * height
    decoder = zlib.decompressobj()
    pixels = decoder.decompress(b"".join(idat), expected + 1)
    pixels += decoder.flush()
    if len(pixels) != expected or decoder.unused_data or not decoder.eof:
        raise ValueError("Truncated or oversized image pixels")
    prev = bytearray(stride)
    unique = set()
    row_idx = 0
    byte_idx = 0
    while row_idx < height:
        mode = pixels[byte_idx]
        raw = pixels[byte_idx + 1: byte_idx + stride + 1]
        if len(raw) != stride or mode > 4:
            raise ValueError("Invalid PNG scanline")
        row = bytearray(raw)
        for i in range(stride):
            left = row[i - bpp] if i >= bpp else 0
            above = prev[i]
            upper_left = prev[i - bpp] if i >= bpp else 0
            if mode == 1:
                predictor = left
            elif mode == 2:
                predictor = above
            elif mode == 3:
                predictor = (left + above) // 2
            elif mode == 4:
                p = left + above - upper_left
                d = (abs(p - left), abs(p - above), abs(p - upper_left))
                predictor = (left, above, upper_left)[d.index(min(d))]
            else:
                predictor = 0
            row[i] = (row[i] + predictor) & 0xFF
        if row_idx % max(1, height // 80) == 0:
            for x in range(0, width, max(1, width // 80)):
                unique.add(bytes(row[x * bpp: x * bpp + 3]))
        prev = row
        byte_idx += stride + 1
        row_idx += 1
    if len(unique) < 8:
        raise ValueError(f"Blank/low-diversity screenshot: {len(unique)} sampled RGB colors")
    return len(unique)


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("image", type=Path)
    parser.add_argument("--viewport", required=True, help="expected WIDTHxHEIGHT")
    args = parser.parse_args()
    try:
        width_text, height_text = args.viewport.split("x")
        unique = verify(args.image, int(width_text), int(height_text))
        print(f"PNG_PIXELS_VERIFIED size={width_text}x{height_text} unique_sample_colors={unique}")
        return 0
    except (OSError, ValueError, zlib.error, struct.error) as exc:
        print(f"PNG_PIXELS_REJECTED: {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
