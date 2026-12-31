import { describe, expect, it } from "vitest";
import { fechaArgentina, rangoArgentina, tituloDelDia } from "./fechas";

describe("fechas", () => {
  it("uses the Argentine day, not the UTC one", () => {
    const noche = Date.parse("2026-12-11T01:30:00Z"); // 22:30 on the 10th in Buenos Aires
    expect(fechaArgentina(0, noche)).toBe("2026-12-10");
    expect(fechaArgentina(10, noche)).toBe("2026-11-30");
    expect(fechaArgentina(0, Date.parse("2026-12-11T03:00:00Z"))).toBe("2026-12-11");
  });

  it("a day goes from midnight to midnight in Argentina", () => {
    expect(rangoArgentina("2026-12-10", "2026-12-10")).toEqual(["2026-12-10T03:00:00.000Z", "2026-12-11T02:59:59.999Z"]);
  });

  it("names the business day by its till", () => {
    expect(tituloDelDia(null, null).titulo).toBe("Hoy");
    expect(tituloDelDia("2026-12-10T21:00:00Z", null)).toEqual({ titulo: "Hoy", detalle: "Caja abierta desde el 10/12 a las 18:00" });
    expect(tituloDelDia("2026-12-10T21:00:00Z", "2026-12-11T04:30:00Z")).toEqual({ titulo: "Última caja", detalle: "10/12, de 18:00 a 01:30" });
  });
});
