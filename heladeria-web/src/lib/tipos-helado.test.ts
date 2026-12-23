import { describe, expect, it } from "vitest";
import { agruparPorTipo, getTipo, textoSabores } from "./tipos-helado";
import type { ProductoResponse } from "./types";

const producto = (idProducto: number, categoria: string) =>
  ({ idProducto, categoria: { idCategoria: idProducto, nombre: categoria, requiereSabores: true } }) as ProductoResponse;

describe("tipos de helado de la tienda", () => {
  it("une las dos categorías de cucuruchos en un solo tipo", () => {
    expect(getTipo("Helado Cucurucho")).toEqual(getTipo("Cucurucho y Vasito"));
  });

  it("una categoría desconocida conserva su nombre", () => {
    expect(getTipo("Tortas Heladas")).toMatchObject({ id: "tortas-heladas", nombre: "Tortas Heladas", grupo: "otros" });
  });

  it("agrupa en el orden de la tienda sin perder productos", () => {
    const tipos = agruparPorTipo([
      producto(1, "Tortas Heladas"), producto(2, "Postre"), producto(3, "Helado Pote"),
      producto(4, "Helado Palito"), producto(5, "Cucurucho y Vasito"), producto(6, "Helado Cucurucho"),
    ]);
    expect(tipos.map((t) => t.id)).toEqual(["cucuruchos-y-vasitos", "palitos", "potes", "postres", "tortas-heladas"]);
    expect(tipos.flatMap((t) => t.productos)).toHaveLength(6);
  });

  it("ordena los potes por tamaño", () => {
    const pote = (id: number, gramosPorUnidad: number) => ({ ...producto(id, "Helado Pote"), gramosPorUnidad });
    const [potes] = agruparPorTipo([pote(1, 1000), pote(2, 250), pote(3, 750), pote(4, 500)]);
    expect(potes.productos.map((p) => p.gramosPorUnidad)).toEqual([250, 500, 750, 1000]);
  });

  it("escribe la cantidad de sabores en singular y plural", () => {
    expect(textoSabores(1)).toBe("1 sabor");
    expect(textoSabores(3)).toBe("Hasta 3 sabores");
  });
});
