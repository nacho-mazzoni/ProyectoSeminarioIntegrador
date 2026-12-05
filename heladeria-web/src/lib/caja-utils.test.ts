import { describe, expect, it } from "vitest";
import { calcularDiferencia, parseMonto, totalBilletes } from "@/lib/caja-utils";

describe("caja", () => {
  it("never invents an amount: empty or invalid text is null", () => {
    expect(parseMonto("")).toBeNull();
    expect(parseMonto("   ")).toBeNull();
    expect(parseMonto("abc")).toBeNull();
    expect(parseMonto("-5")).toBeNull();
    expect(parseMonto("20000")).toBe(20000);
    expect(parseMonto("1500,50")).toBe(1500.5);
    expect(parseMonto("0")).toBe(0);
  });

  it("adds up the count by banknote and ignores invalid counts", () => {
    expect(totalBilletes({ 10000: 2, 1000: 3, 500: 1 })).toBe(23500);
    expect(totalBilletes({ 1000: -2, 500: 1.5, 100: 0 })).toBe(0);
    expect(totalBilletes({})).toBe(0);
  });

  it("flags the difference between counted and expected cash", () => {
    expect(calcularDiferencia(30000, 30000)).toEqual({ monto: 0, estado: "cuadra" });
    expect(calcularDiferencia(29900, 30000)).toEqual({ monto: -100, estado: "falta" });
    expect(calcularDiferencia(30250.5, 30000)).toEqual({ monto: 250.5, estado: "sobra" });
    expect(calcularDiferencia(0.3, 0.1 + 0.2).estado).toBe("cuadra");
  });
});
