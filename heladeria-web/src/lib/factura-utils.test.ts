import { describe, expect, it } from "vitest";
import { codigoComprobante, cuitValido, documentoReceptor, formatearCuit, sinIva } from "@/lib/factura-utils";

describe("factura", () => {
  it("formats CUIT and customer document like the printed invoice", () => {
    expect(formatearCuit(20123456786)).toBe("20-12345678-6");
    expect(documentoReceptor({ docTipo: 80, docNro: 30712345671 })).toBe("CUIT 30-71234567-1");
    expect(documentoReceptor({ docTipo: 96, docNro: 30123456 })).toBe("DNI 30123456");
    expect(documentoReceptor({ docTipo: 99, docNro: 0 })).toBe("");
    expect(codigoComprobante(6)).toBe("006");
  });

  it("checks the CUIT digit like the server", () => {
    expect(cuitValido("20-12345678-6")).toBe(true);
    expect(cuitValido("30712345671")).toBe(true);
    expect(cuitValido("20123456787")).toBe(false);
    expect(cuitValido("123")).toBe(false);
  });

  it("takes VAT out of a price", () => {
    expect(sinIva(1000)).toBe(826.45);
  });
});
