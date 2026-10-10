"""Check APK native ELF LOAD segments and ZIP alignment for 16 KB devices."""
import struct
import sys
import zipfile

failed = False
with zipfile.ZipFile(sys.argv[1]) as archive, open(sys.argv[1], "rb") as apk:
    for entry in archive.infolist():
        if not entry.filename.endswith(".so"):
            continue
        data = archive.read(entry)
        if data[:4] != b"\x7fELF" or data[5] != 1:
            raise SystemExit(f"Unsupported ELF: {entry.filename}")
        bits64 = data[4] == 2
        offset = struct.unpack_from("<Q" if bits64 else "<I", data, 32 if bits64 else 28)[0]
        size, count = struct.unpack_from("<HH", data, 54 if bits64 else 42)
        alignments = []
        for index in range(count):
            position = offset + index * size
            if struct.unpack_from("<I", data, position)[0] == 1:
                alignments.append(struct.unpack_from("<Q" if bits64 else "<I", data,
                                                     position + (48 if bits64 else 28))[0])
        apk.seek(entry.header_offset + 26)
        name_length, extra_length = struct.unpack("<HH", apk.read(4))
        payload = entry.header_offset + 30 + name_length + extra_length
        zip_ok = entry.compress_type != zipfile.ZIP_STORED or payload % 16384 == 0
        # Android's 16 KB devices use 64-bit ABIs. Report 32-bit libraries separately.
        elf_ok = bool(alignments) and min(alignments) >= 16384
        required = bits64
        failed |= required and not (elf_ok and zip_ok)
        print(f"{entry.filename}: ELF={alignments}, ZIP16K={zip_ok}, "
              f"{'PASS' if elf_ok and zip_ok else ('FAIL' if required else '32-bit only')}")
raise SystemExit(1 if failed else 0)
