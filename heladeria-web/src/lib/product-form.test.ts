import { describe, expect, it } from "vitest";
import { tipoConsumo } from "./product-form";

describe("tipoConsumo", () => {
  it("reconoce el consumo por el nombre de la categoría", () => {
    expect(tipoConsumo("Helado Pote")).toBe("pote");
    expect(tipoConsumo("Cucurucho y Vasito")).toBe("bocha");
    expect(tipoConsumo("Helado Palito")).toBe("ninguno");
    expect(tipoConsumo("Postre")).toBe("ninguno");
    expect(tipoConsumo("Tortas")).toBe("otro");
  });
});
