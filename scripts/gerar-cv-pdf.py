#!/usr/bin/env python3
"""Gera um CV em PDF com texto (para os testes de ponta a ponta).

Uso: python3 scripts/gerar-cv-pdf.py SAIDA.pdf "linha 1" "linha 2" ...
"""
import sys


def pdf_com_texto(linhas):
    def escapar(s):
        return s.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")

    conteudo = ["BT /F1 11 Tf 50 800 Td 14 TL"]
    conteudo += [f"({escapar(l)}) Tj T*" for l in linhas]
    conteudo.append("ET")
    stream = "\n".join(conteudo).encode("latin-1")
    objetos = [
        b"<< /Type /Catalog /Pages 2 0 R >>",
        b"<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
        b"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] "
        b"/Resources << /Font << /F1 5 0 R >> >> /Contents 4 0 R >>",
        b"<< /Length " + str(len(stream)).encode() + b" >>\nstream\n" + stream + b"\nendstream",
        b"<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
    ]
    saida = bytearray(b"%PDF-1.4\n")
    posicoes = []
    for n, corpo in enumerate(objetos, start=1):
        posicoes.append(len(saida))
        saida += f"{n} 0 obj\n".encode() + corpo + b"\nendobj\n"
    xref = len(saida)
    saida += f"xref\n0 {len(objetos) + 1}\n0000000000 65535 f \n".encode()
    for p in posicoes:
        saida += f"{p:010d} 00000 n \n".encode()
    saida += f"trailer\n<< /Size {len(objetos) + 1} /Root 1 0 R >>\nstartxref\n{xref}\n%%EOF\n".encode()
    return bytes(saida)


if __name__ == "__main__":
    with open(sys.argv[1], "wb") as f:
        f.write(pdf_com_texto(sys.argv[2:]))
