#!/usr/bin/env python3
import os, struct, zipfile
from PIL import Image, ImageDraw
D = os.path.dirname(os.path.abspath(__file__))
BN = "সন্ধ্যার আলো নদীর জলে মিলিয়ে যাচ্ছিল। পাঠকবন্ধুতে বই পড়া সহজ।"
BN2 = "দ্বিতীয় অনুচ্ছেদ: গল্প এগিয়ে চলল।"
import base64, io
from PIL import ImageFont
BNFONT = "/usr/share/fonts/truetype/noto/NotoSerifBengali-Bold.ttf"
def cover_png(title, author, top, bottom, size=(480,672)):
    img = Image.new("RGB", size, top); d = ImageDraw.Draw(img)
    for y in range(size[1]):
        t = y / size[1]
        d.line([(0,y),(size[0],y)], fill=tuple(int(top[i]+(bottom[i]-top[i])*t) for i in range(3)))
    d.rectangle([0,0,26,size[1]], fill=(0,0,0))
    d.rounded_rectangle([52,36,size[0]-36,size[1]-36], radius=18, outline=(255,255,255), width=3)
    d.text((size[0]//2+12,150), title, font=ImageFont.truetype(BNFONT,54), fill=(255,248,235), anchor="ma")
    d.line([size[0]//2-36,250,size[0]//2+60,250], fill=(255,220,150), width=4)
    if author:
        d.text((size[0]//2+12,size[1]-90), author, font=ImageFont.truetype(BNFONT,34), fill=(245,233,213), anchor="ma")
    buf = io.BytesIO(); img.save(buf,"PNG"); return buf.getvalue()
def inline_png():
    img = Image.new("RGB",(720,420),(16,42,67)); d = ImageDraw.Draw(img)
    d.ellipse([300,60,420,180], fill=(250,204,21))
    d.polygon([(0,420),(240,220),(420,420)], fill=(20,101,58))
    d.polygon([(300,420),(540,200),(720,420)], fill=(15,118,110))
    buf = io.BytesIO(); img.save(buf,"PNG"); return buf.getvalue()


# TXT
open(f"{D}/sample.txt","w",encoding="utf-8").write(f"নমুনা বই\n\n{BN}\n\n{BN2}\n")
# HTML
open(f"{D}/sample.html","w",encoding="utf-8").write(
 f"<html><head><title>HTML নমুনা</title><style>p{{color:red}}</style></head>"
 f"<body><h1>HTML নমুনা</h1><p>{BN}</p><p>{BN2}</p><script>alert(1)</script></body></html>")
# FB2
open(f"{D}/sample.fb2","w",encoding="utf-8").write(
 f'''<?xml version="1.0" encoding="utf-8"?>
<FictionBook><description><title-info><author><first-name>রবীন্দ্রনাথ</first-name>
<last-name>ঠাকুর</last-name></author><book-title>FB2 নমুনা</book-title></title-info></description>
<body><section><title><p>প্রথম অধ্যায়</p></title><p>{BN}</p><p>{BN2}</p></section></body></FictionBook>''')
fb2 = open(f"{D}/sample.fb2", encoding="utf-8").read()
fb2 = fb2.replace("<book-title>FB2 নমুনা</book-title>",
  '<book-title>FB2 নমুনা</book-title><coverpage><image xlink:href="#cover.png"/></coverpage>')
fb2 = fb2.replace("</FictionBook>",
  '<binary id="cover.png" content-type="image/png">'
  + base64.b64encode(cover_png("FB2 নমুনা","রবীন্দ্রনাথ ঠাকুর",(15,118,110),(6,63,58))).decode()
  + '</binary></FictionBook>')
open(f"{D}/sample.fb2","w",encoding="utf-8").write(fb2)
# RTF with unicode escapes for Bengali
def rtf_escape(s):
    out=""
    for ch in s:
        o=ord(ch)
        if o<128: out+=ch
        else:
            v=o if o<32768 else o-65536
            out+=f"\\u{v}?"
    return out
open(f"{D}/sample.rtf","w",encoding="ascii").write(
 "{\\rtf1\\ansi\\deff0{\\fonttbl{\\f0 Arial;}}\\f0\\fs24 "
 + rtf_escape("RTF নমুনা") + "\\par " + rtf_escape(BN) + "\\par " + rtf_escape(BN2) + "}")
# EPUB
with zipfile.ZipFile(f"{D}/sample.epub","w") as z:
    z.writestr("mimetype","application/epub+zip")
    z.writestr("META-INF/container.xml",
      '<?xml version="1.0"?><container><rootfiles>'
      '<rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>'
      '</rootfiles></container>')
    z.writestr("OEBPS/content.opf",
      '<?xml version="1.0"?><package><metadata>'
      '<dc:title>EPUB নমুনা</dc:title><dc:creator>পরীক্ষা লেখক</dc:creator>'
      '<meta name="cover" content="cover-img"/></metadata>'
      '<manifest><item id="c1" href="ch1.xhtml" media-type="application/xhtml+xml"/>'
      '<item id="c2" href="ch2.xhtml" media-type="application/xhtml+xml"/>'
      '<item id="cover-img" href="images/cover.png" media-type="image/png" properties="cover-image"/>'
      '<item id="inline-img" href="images/inline.png" media-type="image/png"/></manifest>'
      '<spine><itemref idref="c1"/><itemref idref="c2"/></spine></package>')
    z.writestr("OEBPS/images/cover.png",cover_png("গল্পগুচ্ছ","রবীন্দ্রনাথ ঠাকুর",(190,40,80),(110,18,55)))
    z.writestr("OEBPS/images/inline.png",inline_png())
    z.writestr("OEBPS/ch1.xhtml",f'<html><body><h1>EPUB নমুনা</h1><p>{BN}</p><img src="images/inline.png" alt="ছবি"/></body></html>')
    z.writestr("OEBPS/ch2.xhtml",f"<html><body><p>{BN2}</p></body></html>")
# DOCX
with zipfile.ZipFile(f"{D}/sample.docx","w") as z:
    z.writestr("[Content_Types].xml","<Types/>")
    z.writestr("docProps/core.xml",
      '<cp:coreProperties><dc:title>DOCX নমুনা</dc:title><dc:creator>পরীক্ষা লেখক</dc:creator></cp:coreProperties>')
    z.writestr("word/document.xml",
      f'<w:document><w:body><w:p><w:r><w:t>DOCX নমুনা</w:t></w:r></w:p>'
      f'<w:p><w:r><w:t>{BN}</w:t></w:r></w:p><w:p><w:r><w:t>{BN2}</w:t></w:r></w:p></w:body></w:document>')
    z.writestr("word/media/image1.png",cover_png("DOCX নমুনা","পরীক্ষা লেখক",(37,80,200),(18,40,120)))
# CBZ (natural order test: page2 before page10 in zip order)
with zipfile.ZipFile(f"{D}/sample.cbz","w") as z:
    for name,label,color in [("page10.png","10",(30,64,175)),("page2.png","2",(154,52,18)),("page1.png","1",(20,101,58))]:
        img=Image.new("RGB",(600,900),color); d=ImageDraw.Draw(img)
        d.text((260,420),label,fill=(255,255,255))
        import io; buf=io.BytesIO(); img.save(buf,"PNG")
        z.writestr(name,buf.getvalue())
# MOBI uncompressed (compression=1) + title
text=f"<html><body><h1>MOBI নমুনা</h1><p>{BN}</p><p>{BN2}</p></body></html>".encode("utf-8")
title="MOBI নমুনা".encode("utf-8")
mobi_len=264
exth=b"EXTH"+struct.pack(">II",24,1)+struct.pack(">III",201,12,0)
rec0_len=16+mobi_len+len(exth)+len(title)
rec0=bytearray(rec0_len)
struct.pack_into(">H",rec0,0,1)          # compression none
struct.pack_into(">I",rec0,4,len(text))  # text length
struct.pack_into(">H",rec0,8,1)          # record count (text records)
struct.pack_into(">H",rec0,10,4096)      # record size
struct.pack_into(">H",rec0,12,0)         # encryption none
rec0[16:20]=b"MOBI"
struct.pack_into(">I",rec0,16+4,mobi_len)
struct.pack_into(">I",rec0,16+12,65001)  # encoding UTF-8
struct.pack_into(">I",rec0,84,16+mobi_len+len(exth))  # full name offset in record 0
struct.pack_into(">I",rec0,88,len(title))
struct.pack_into(">I",rec0,108,2)        # first image record index
struct.pack_into(">I",rec0,128,0x40)     # EXTH flags
rec0[16+mobi_len:16+mobi_len+len(exth)]=exth
rec0[16+mobi_len+len(exth):]=title
header=bytearray(78)
header[0:len(title)]=title[:31]
header[60:68]=b"BOOKMOBI"
struct.pack_into(">H",header,76,3)       # num records: header, text, cover
rec_table_len=3*8+2
off0=78+rec_table_len
off1=off0+len(rec0)
cover_img=cover_png("MOBI নমুনা","",(124,58,237),(59,20,112))
off2=off1+len(text)
entries=(struct.pack(">I",off0)+b"\x00\x00\x00\x00"+struct.pack(">I",off1)+b"\x00\x00\x00\x01"
         +struct.pack(">I",off2)+b"\x00\x00\x00\x02"+b"\x00\x00")
open(f"{D}/sample.mobi","wb").write(bytes(header)+entries+bytes(rec0)+text+cover_img)
# MOBI PalmDOC-compressed variant: literal-run encode text in <=8 byte chunks
def palmdoc_literal(data):
    out=bytearray()
    for i in range(0,len(data),8):
        chunk=data[i:i+8]; out.append(len(chunk)); out+=chunk
    return bytes(out)
comp=palmdoc_literal(text)
rec0c=bytearray(rec0); struct.pack_into(">H",rec0c,0,2)
off1c=off0+len(rec0c)
off2c=off1c+len(comp)
entries_c=(struct.pack(">I",off0)+b"\x00\x00\x00\x00"+struct.pack(">I",off1c)+b"\x00\x00\x00\x01"
           +struct.pack(">I",off2c)+b"\x00\x00\x00\x02"+b"\x00\x00")
open(f"{D}/sample-palmdoc.mobi","wb").write(bytes(header)+entries_c+bytes(rec0c)+comp+cover_img)
# Minimal PDF (1 page, Helvetica text)
objs=[]
objs.append(b"<< /Type /Catalog /Pages 2 0 R >>")
objs.append(b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>")
objs.append(b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>")
stream=b"BT /F1 28 Tf 72 760 Td (PathokBondhu sample PDF) Tj ET"
objs.append(b"<< /Length %d >>\nstream\n%s\nendstream"%(len(stream),stream))
objs.append(b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")
out=b"%PDF-1.4\n"; offsets=[]
for i,o in enumerate(objs,1):
    offsets.append(len(out)); out+=b"%d 0 obj\n%s\nendobj\n"%(i,o)
xref=len(out)
out+=b"xref\n0 %d\n0000000000 65535 f \n"%(len(objs)+1)
for off in offsets: out+=b"%010d 00000 n \n"%off
out+=b"trailer\n<< /Size %d /Root 1 0 R >>\nstartxref\n%d\n%%%%EOF"%(len(objs)+1,xref)
open(f"{D}/sample.pdf","wb").write(out)
print("samples:",sorted(os.listdir(D)))
