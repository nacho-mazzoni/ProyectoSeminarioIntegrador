import { describe, expect, it } from "vitest";
import {
  bochasFaltantes,
  completarConGusto,
  puedeRegistrar,
  restarGusto,
  resumenLinea,
  saboresParaLinea,
  sumarGusto,
  toRegistroRequest,
} from "@/lib/gustos-utils";
import type { GustoPendienteResponse, SaborResponse } from "@/lib/types";

const cucurucho: GustoPendienteResponse = {
  idDetalle: 1,
  idPedido: 1,
  numeroSeguimiento: "RH-1",
  fecha: "2026-12-05T12:00:00Z",
  idProducto: 1,
  producto: "Cucurucho",
  cantidad: 2,
  tipoConsumo: "BOCHA",
  bochasTotales: 4,
  idsSaborPermitidos: [],
};

const pote: GustoPendienteResponse = {
  ...cucurucho,
  producto: "Pote 1 Kg",
  cantidad: 1,
  tipoConsumo: "PESO",
  bochasTotales: null,
  maxGustos: 2,
};

const sabor = (idSabor: number, nombre: string): SaborResponse => ({
  idSabor,
  nombre,
  stockGramos: 5000,
  gramosPorBalde: 5000,
  stockMinimoGramos: 0,
  stockBaldes: 1,
  bajoMinimo: false,
  disponible: true,
  agotadoAuto: false,
  color: null,
  conChips: false,
  conVetas: false,
  conFruta: false,
});

describe("gustos del mostrador", () => {
  it("only lets a cone line be registered when every scoop is assigned", () => {
    let sel = sumarGusto(cucurucho, {}, 1);
    expect(puedeRegistrar(cucurucho, sel)).toBe(false);
    expect(bochasFaltantes(cucurucho, sel)).toBe(3);

    sel = completarConGusto(cucurucho, sel, 2);
    expect(sel).toEqual({ 1: 1, 2: 3 });
    expect(puedeRegistrar(cucurucho, sel)).toBe(true);
    expect(bochasFaltantes(cucurucho, sel)).toBe(0);
  });

  it("does not exceed the sold scoops", () => {
    const completo = { 1: 4 };
    expect(sumarGusto(cucurucho, completo, 2)).toBe(completo);
  });

  it("removes a flavour when its last scoop is taken off", () => {
    expect(restarGusto({ 1: 2, 2: 1 }, 2)).toEqual({ 1: 2 });
    expect(restarGusto({ 1: 2 }, 1)).toEqual({ 1: 1 });
    const vacia = {};
    expect(restarGusto(vacia, 9)).toBe(vacia);
  });

  it("limits the flavours of a pot and accepts uneven shares", () => {
    let sel = sumarGusto(pote, {}, 1);
    sel = sumarGusto(pote, sel, 1);
    sel = sumarGusto(pote, sel, 2);
    expect(sel).toEqual({ 1: 2, 2: 1 });
    expect(puedeRegistrar(pote, sel)).toBe(true);
    expect(sumarGusto(pote, sel, 3)).toBe(sel); // third flavour: max is 2
    expect(puedeRegistrar(pote, {})).toBe(false);
  });

  it("builds the request without empty entries", () => {
    expect(toRegistroRequest({ 1: 3, 2: 0, 3: 1 })).toEqual({
      gustos: [
        { idSabor: 1, bochas: 3 },
        { idSabor: 3, bochas: 1 },
      ],
    });
  });

  it("offers the product's flavours sorted, or all of them when it has none", () => {
    const todos = [sabor(2, "Vainilla"), sabor(1, "Chocolate"), sabor(3, "Frutilla")];
    expect(saboresParaLinea(cucurucho, todos).map((s) => s.nombre)).toEqual(["Chocolate", "Frutilla", "Vainilla"]);
    expect(saboresParaLinea({ ...cucurucho, idsSaborPermitidos: [2, 3] }, todos).map((s) => s.nombre)).toEqual(["Frutilla", "Vainilla"]);
  });

  it("summarises what to serve", () => {
    expect(resumenLinea(cucurucho)).toBe("4 bochas en total");
    expect(resumenLinea(pote)).toBe("hasta 2 gustos");
  });
});
