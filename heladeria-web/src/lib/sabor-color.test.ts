import { describe, expect, it } from "vitest";
import { getSaborColor } from "./sabor-color";

describe("getSaborColor", () => {
  it("ignora tildes y mayúsculas", () => {
    expect(getSaborColor("LIMÓN").fondo).toBe("var(--sabor-limon)");
  });

  it("prioriza el nombre específico sobre el genérico", () => {
    expect(getSaborColor("Chocolate Blanco")).toEqual({ fondo: "var(--sabor-crema)", oscuro: false });
    expect(getSaborColor("Chocolate")).toEqual({ fondo: "var(--sabor-chocolate)", oscuro: true });
    expect(getSaborColor("Dulce de Leche Granizado").fondo).toBe("var(--sabor-dulce-de-leche)");
  });

  it("usa el dorado de la marca para un sabor desconocido", () => {
    expect(getSaborColor("Sabor nuevo")).toEqual({ fondo: "var(--dorado)", oscuro: false });
  });
});
