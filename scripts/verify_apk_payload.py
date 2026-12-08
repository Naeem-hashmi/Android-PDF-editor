#!/usr/bin/env python3
"""Inspect actual packaged OCR, compression and 16 KB ARM64 ELF compatibility."""
import hashlib
from pathlib import Path
import struct
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]

def verify(path):
    with zipfile.ZipFile(path) as archive:
        for language in ("eng", "urd"):
            name = f"assets/tessdata/{language}.traineddata"
            expected = (ROOT / "app/src/main" / name).read_bytes()
            assert hashlib.sha256(archive.read(name)).digest() == hashlib.sha256(expected).digest(), name
            assert archive.getinfo(name).compress_type == zipfile.ZIP_DEFLATED, name
        native = [item for item in archive.infolist() if item.filename.startswith("lib/") and item.filename.endswith(".so")]
        assert native, "No native OCR payload"
        for item in native:
            assert item.compress_type == zipfile.ZIP_DEFLATED, item.filename
            if not item.filename.startswith("lib/arm64-v8a/"):
                continue
            data = archive.read(item)
            assert data[:5] == b"\x7fELF\x02", item.filename
            endian = "<" if data[5] == 1 else ">"
            offset = struct.unpack_from(endian + "Q", data, 32)[0]
            entry_size, count = struct.unpack_from(endian + "HH", data, 54)
            for index in range(count):
                header = struct.unpack_from(endian + "IIQQQQQQ", data, offset + entry_size * index)
                if header[0] == 1:
                    assert header[7] >= 16384, f"{item.filename}: load segment is not 16 KB aligned"
                    assert (header[2] - header[3]) % 16384 == 0, item.filename
    print(f"{Path(path).name}: OCR intact, native/model compression checked, ARM64 16 KB alignment checked")

if __name__ == "__main__":
    if len(sys.argv) < 2:
        raise SystemExit("Usage: verify_apk_payload.py APK [APK ...]")
    for apk in sys.argv[1:]:
        verify(apk)
