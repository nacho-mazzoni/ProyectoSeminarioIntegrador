import { describe, expect, it } from "vitest";
import { baldesAGramos, formatBaldes, formatGramos, gramosABaldes } from "./stock-utils";

describe("stock-utils", () => {
  it("convierte gramos a baldes con decimales", () => {
    expect(gramosABaldes(12000, 5000)).toBe(2.4);
    expect(gramosABaldes(0, 5000)).toBe(0);
    expect(gramosABaldes(100, 0)).toBe(0);
  });

  it("convierte baldes a gramos redondeando", () => {
    expect(baldesAGramos(1.5, 5000)).toBe(7500);
    expect(baldesAGramos(0.333, 5000)).toBe(1665);
  });

  it("muestra los baldes en formato es-AR con singular y plural", () => {
    expect(formatBaldes(12000, 5000)).toBe("2,4 baldes");
    expect(formatBaldes(5000, 5000)).toBe("1 balde");
    expect(formatBaldes(0, 5000)).toBe("0 baldes");
  });

  it("muestra el signo de los movimientos", () => {
    expect(formatBaldes(7500, 5000, true)).toBe("+1,5 baldes");
    expect(formatBaldes(-2500, 5000, true)).toBe("−0,5 baldes");
    expect(formatGramos(-334, true)).toBe("−334 g");
    expect(formatGramos(7500, true)).toBe("+7.500 g");
  });
});
