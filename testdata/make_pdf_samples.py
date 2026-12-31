#!/usr/bin/env python3
"""Generate PDF samples for PdfText harness tests:
- sample-text.pdf: FlateDecode content, Tj literal + TJ array (English)
- sample-bengali.pdf: ToUnicode CMap mapping custom 2-byte codes to Bengali
- sample-image.pdf: no text layer at all (must extract null)
"""
import zlib, os
HERE = os.path.dirname(os.path.abspath(__file__))

def build(objs, path):
    out = bytearray(b"%PDF-1.4\n")
    offsets = []
    for i, body in enumerate(objs, 1):
        offsets.append(len(out))
        out += f"{i} 0 obj\n".encode() + body + b"\nendobj\n"
    xref = len(out)
    out += f"xref\n0 {len(objs)+1}\n0000000000 65535 f \n".encode()
    for off in offsets:
        out += f"{off:010d} 00000 n \n".encode()
    out += f"trailer\n<< /Size {len(objs)+1} /Root 1 0 R >>\nstartxref\n{xref}\n%%EOF".encode()
    open(os.path.join(HERE, path), "wb").write(out)
    print(path, len(out))

def stream(data: bytes, extra=b""):
    return b"<< /Length " + str(len(data)).encode() + extra + b" >>\nstream\n" + data + b"\nendstream"

# 1) English text, flate content, Tj + TJ
content = (b"BT /F1 24 Tf 72 760 Td (PathokBondhu sample PDF page) Tj ET\n"
           b"BT /F1 18 Tf 72 720 Td [(Second) -250 (line here)] TJ ET")
build([
    b"<< /Type /Catalog /Pages 2 0 R >>",
    b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
    b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R "
    b"/Resources << /Font << /F1 5 0 R >> >> >>",
    stream(zlib.compress(content), b" /Filter /FlateDecode"),
    b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
], "sample-text.pdf")

# 2) Bengali via ToUnicode: codes 0001.. map to Bengali chars of the line
line = "পাঠকবন্ধুতে বই পড়া সহজ"
chars = sorted(set(line))
code = {c: i + 1 for i, c in enumerate(chars)}
bfchar = "\n".join(
    f"<{code[c]:04X}> <{ord(c):04X}>" for c in chars)
cmap = (" /CIDInit /ProcSet findresource begin\n12 dict begin\nbegincmap\n"
        "1 begincodespacerange\n<0000> <FFFF>\nendcodespacerange\n"
        f"{len(chars)} beginbfchar\n{bfchar}\nendbfchar\n"
        "endcmap\nCMapName currentdict /CMap defineresource pop\nend\nend")
hextext = "".join(f"{code[c]:04X}" for c in line)
content2 = f"BT /F1 24 Tf 72 760 Td <{hextext}> Tj ET".encode()
build([
    b"<< /Type /Catalog /Pages 2 0 R >>",
    b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
    b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R "
    b"/Resources << /Font << /F1 5 0 R >> >> >>",
    stream(zlib.compress(content2), b" /Filter /FlateDecode"),
    b"<< /Type /Font /Subtype /Type0 /BaseFont /FakeBengali /ToUnicode 6 0 R >>",
    stream(cmap.encode()),
], "sample-bengali.pdf")

# 3) No text layer: drawing ops only
content3 = b"1 0 0 rg 100 100 400 600 re f"
build([
    b"<< /Type /Catalog /Pages 2 0 R >>",
    b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
    b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R >>",
    stream(content3),
], "sample-image.pdf")
