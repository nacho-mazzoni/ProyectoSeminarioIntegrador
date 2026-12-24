import { describe, expect, it } from "vitest";
import { getSaborColor } from "./sabor-color";

describe("getSaborColor", () => {
  it("ignora tildes y mayúsculas", () => {
    expect(getSaborColor({ nombre: "LIMÓN" }).fondo).toBe("var(--sabor-limon)");
  });

  it("prioriza el nombre específico sobre el genérico", () => {
    expect(getSaborColor({ nombre: "Chocolate Blanco" })).toEqual({ fondo: "var(--sabor-crema)", oscuro: false });
    expect(getSaborColor({ nombre: "Chocolate" })).toEqual({ fondo: "var(--sabor-chocolate)", oscuro: true });
    expect(getSaborColor({ nombre: "Dulce de Leche Granizado" }).fondo).toBe("var(--sabor-dulce-de-leche)");
  });

  it("usa el dorado de la marca para un sabor desconocido", () => {
    expect(getSaborColor({ nombre: "Sabor nuevo" })).toEqual({ fondo: "var(--dorado)", oscuro: false });
  });

  it("el color elegido en el panel manda sobre el nombre, con texto legible", () => {
    expect(getSaborColor({ nombre: "Chocolate", color: "#F4E2AC" })).toEqual({ fondo: "#F4E2AC", oscuro: false });
    expect(getSaborColor({ nombre: "Uva", color: "#4B2A63" })).toEqual({ fondo: "#4B2A63", oscuro: true });
    expect(getSaborColor({ nombre: "Limón", color: null }).fondo).toBe("var(--sabor-limon)");
  });
});
