import { describe, expect, it } from "vitest";
import { agruparSabores, filasMosaico } from "./sabores-utils";

describe("agruparSabores", () => {
  it("agrupa por tipo, en orden fijo y sin categorías vacías", () => {
    const nombres = ["Vainilla", "Limón", "Dulce de Leche Granizado", "Chocolate", "Menta Granizada"];
    expect(agruparSabores(nombres.map((nombre) => ({ nombre }))).map((g) => [g.nombre, g.sabores.map((s) => s.nombre)])).toEqual([
      ["Chocolates", ["Chocolate"]],
      ["Dulces de Leche", ["Dulce de Leche Granizado"]],
      ["Frutales", ["Limón"]],
      ["Cremas", ["Vainilla", "Menta Granizada"]],
    ]);
  });

  it("no pierde un sabor desconocido", () => {
    expect(agruparSabores([{ nombre: "Sabor nuevo" }])).toEqual([{ nombre: "Cremas", sabores: [{ nombre: "Sabor nuevo" }] }]);
  });
});

describe("filasMosaico", () => {
  it.each([[0, []], [1, [1]], [3, [3]], [5, [3, 2]], [6, [3, 3]], [7, [4, 3]], [8, [4, 4]], [9, [3, 3, 3]], [13, [4, 3, 3, 3]]])(
    "reparte %i sabores en filas completas de hasta 4", (total, filas) => {
      expect(filasMosaico(total, 4)).toEqual(filas);
    },
  );
});
