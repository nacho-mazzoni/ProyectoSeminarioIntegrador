"use client";

import { useMemo, useState, type ReactNode } from "react";
import { ArrowDown, ArrowUp, ChevronLeft, ChevronRight, Search, X } from "lucide-react";
import { cn } from "@/lib/utils";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";

export interface Columna<T> {
  id: string;
  header: ReactNode;
  cell: (fila: T) => ReactNode;
  /** Valor por el que se ordena; sin esto la columna no es ordenable. */
  orden?: (fila: T) => string | number | null | undefined;
  align?: "left" | "right" | "center";
  className?: string;
  /** Oculta la columna por debajo de este ancho de pantalla. */
  ocultarDebajo?: "sm" | "md" | "lg";
}

interface DataTableProps<T> {
  columnas: Columna<T>[];
  datos: T[] | undefined;
  idFila: (fila: T) => string | number;
  cargando?: boolean;
  /** Texto en el que busca el filtro; sin esto no se muestra el buscador. */
  textoBusqueda?: (fila: T) => string;
  /** Valor inicial del buscador (p. ej. viene de la URL). */
  busquedaInicial?: string;
  placeholderBusqueda?: string;
  /** Controles extra a la derecha de la barra (filtros, botón "Nuevo"…). */
  barra?: ReactNode;
  porPagina?: number;
  ordenInicial?: { columna: string; asc?: boolean };
  vacio?: ReactNode;
  onFila?: (fila: T) => void;
  claseFila?: (fila: T) => string | undefined;
  className?: string;
}

const OCULTAR = { sm: "max-sm:hidden", md: "max-md:hidden", lg: "max-lg:hidden" } as const;
const ALINEAR = { left: "text-left", right: "text-right", center: "text-center" } as const;

const comparar = (a: string | number | null | undefined, b: string | number | null | undefined) => {
  if (a == null && b == null) return 0;
  if (a == null) return 1;
  if (b == null) return -1;
  if (typeof a === "number" && typeof b === "number") return a - b;
  return String(a).localeCompare(String(b), "es", { numeric: true });
};

/**
 * Tabla compartida del backoffice: orden por columna, buscador, paginación, encabezado fijo y estados
 * de carga/vacío. Densa a propósito: el equipo la usa todo el día. En el celular cada fila se ve como
 * una tarjeta: la primera columna es el título y el resto va con su encabezado al lado.
 */
export function DataTable<T>({
  columnas, datos, idFila, cargando, textoBusqueda, busquedaInicial = "", placeholderBusqueda = "Buscar…", barra,
  porPagina = 25, ordenInicial, vacio, onFila, claseFila, className,
}: DataTableProps<T>) {
  const [busqueda, setBusqueda] = useState(busquedaInicial);
  const [orden, setOrden] = useState(ordenInicial ?? null);
  const [pagina, setPagina] = useState(0);

  const filas = useMemo(() => {
    let resultado = datos ?? [];
    const termino = busqueda.trim().toLowerCase();
    if (termino && textoBusqueda) resultado = resultado.filter((f) => textoBusqueda(f).toLowerCase().includes(termino));
    if (orden) {
      const f = columnas.find((c) => c.id === orden.columna)?.orden;
      const signo = orden.asc === false ? -1 : 1;
      if (f) resultado = [...resultado].sort((a, b) => signo * comparar(f(a), f(b)));
    }
    return resultado;
  }, [datos, busqueda, orden, columnas, textoBusqueda]);

  const paginas = Math.max(1, Math.ceil(filas.length / porPagina));
  const actual = Math.min(pagina, paginas - 1);
  const visibles = filas.slice(actual * porPagina, (actual + 1) * porPagina);

  const alternarOrden = (id: string) => {
    setPagina(0);
    setOrden((prev) => (prev?.columna === id ? (prev.asc === false ? null : { columna: id, asc: false }) : { columna: id, asc: true }));
  };

  return (
    <div className={cn("space-y-3", className)}>
      {(textoBusqueda || barra) && (
        <div className="flex flex-wrap items-center gap-2">
          {textoBusqueda && (
            <div className="relative w-full sm:max-w-xs">
              <Search className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground" />
              <Input
                value={busqueda}
                onChange={(e) => { setBusqueda(e.target.value); setPagina(0); }}
                placeholder={placeholderBusqueda}
                aria-label={placeholderBusqueda}
                className="h-9 pl-9 pr-8"
              />
              {busqueda && (
                <button
                  type="button"
                  aria-label="Limpiar búsqueda"
                  onClick={() => { setBusqueda(""); setPagina(0); }}
                  className="absolute right-2 top-1/2 grid size-5 -translate-y-1/2 place-items-center rounded text-muted-foreground hover:bg-secondary"
                >
                  <X className="size-3.5" />
                </button>
              )}
            </div>
          )}
          {barra && <div className="flex max-w-full min-w-0 flex-wrap items-center gap-2 max-sm:w-full sm:ml-auto">{barra}</div>}
        </div>
      )}

      <div className="rounded-lg border border-border bg-card">
        <div className="overflow-auto sm:max-h-[calc(100dvh-14rem)]">
          <Table className="max-sm:block">
            <TableHeader className="max-sm:hidden sticky top-0 z-10 bg-card shadow-[0_1px_0_var(--border)]">
              <TableRow className="hover:bg-transparent">
                {columnas.map((c) => {
                  const activa = orden?.columna === c.id;
                  return (
                    <TableHead
                      key={c.id}
                      aria-sort={activa ? (orden?.asc === false ? "descending" : "ascending") : undefined}
                      className={cn("h-9 px-3 text-xs font-semibold uppercase tracking-wide text-muted-foreground", ALINEAR[c.align ?? "left"], c.ocultarDebajo && OCULTAR[c.ocultarDebajo], c.className)}
                    >
                      {c.orden ? (
                        <button
                          type="button"
                          onClick={() => alternarOrden(c.id)}
                          className={cn("inline-flex items-center gap-1 pointer-coarse:min-h-10 uppercase hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring", c.align === "right" && "flex-row-reverse")}
                        >
                          {c.header}
                          {activa && (orden?.asc === false ? <ArrowDown className="size-3" /> : <ArrowUp className="size-3" />)}
                        </button>
                      ) : c.header}
                    </TableHead>
                  );
                })}
              </TableRow>
            </TableHeader>
            <TableBody className="max-sm:block">
              {cargando ? (
                Array.from({ length: 6 }).map((_, i) => (
                  <TableRow key={i} className="hover:bg-transparent max-sm:block">
                    {columnas.map((c) => (
                      <TableCell key={c.id} className={cn("px-3 py-2 max-sm:block", c.ocultarDebajo && OCULTAR[c.ocultarDebajo])}><Skeleton className="h-4 w-full max-w-32" /></TableCell>
                    ))}
                  </TableRow>
                ))
              ) : visibles.length === 0 ? (
                <TableRow className="hover:bg-transparent max-sm:block">
                  <TableCell colSpan={columnas.length} className="max-sm:block px-3 py-10 text-center text-sm text-muted-foreground">
                    {vacio ?? (busqueda ? "Sin resultados para esa búsqueda." : "No hay datos para mostrar.")}
                  </TableCell>
                </TableRow>
              ) : (
                visibles.map((fila) => (
                  <TableRow
                    key={idFila(fila)}
                    onClick={onFila ? () => onFila(fila) : undefined}
                    className={cn("max-sm:block max-sm:px-3 max-sm:py-2.5", onFila && "cursor-pointer", claseFila?.(fila))}
                  >
                    {columnas.map((c, i) => {
                      const etiqueta = i > 0 && typeof c.header === "string" ? c.header : undefined;
                      return (
                        <TableCell
                          key={c.id}
                          data-etiqueta={etiqueta}
                          className={cn(
                            "px-3 py-2",
                            ALINEAR[c.align ?? "left"],
                            c.className,
                            c.ocultarDebajo && OCULTAR[c.ocultarDebajo],
                            // Phone: title, "label … value" lines, and the actions on their own line.
                            !(c.ocultarDebajo) && "max-sm:block",
                            "max-sm:w-full max-sm:min-w-0 max-sm:px-0 max-sm:py-1",
                            i === 0 && "max-sm:text-left max-sm:text-base max-sm:font-semibold",
                            etiqueta && "max-sm:flex max-sm:items-center max-sm:justify-between max-sm:gap-4 max-sm:text-right max-sm:before:shrink-0 max-sm:before:text-xs max-sm:before:text-muted-foreground max-sm:before:content-[attr(data-etiqueta)]",
                          )}
                        >
                          {c.cell(fila)}
                        </TableCell>
                      );
                    })}
                  </TableRow>
                ))
              )}
            </TableBody>
          </Table>
        </div>
        {!cargando && filas.length > porPagina && (
          <div className="flex items-center justify-between border-t border-border px-3 py-2 text-xs text-muted-foreground">
            <span>
              {actual * porPagina + 1}–{Math.min(filas.length, (actual + 1) * porPagina)} de {filas.length}
            </span>
            <div className="flex items-center gap-1">
              <Button type="button" variant="outline" size="icon" className="size-7" aria-label="Página anterior" disabled={actual === 0} onClick={() => setPagina(actual - 1)}>
                <ChevronLeft />
              </Button>
              <span className="px-2 tabular-nums">{actual + 1} / {paginas}</span>
              <Button type="button" variant="outline" size="icon" className="size-7" aria-label="Página siguiente" disabled={actual >= paginas - 1} onClick={() => setPagina(actual + 1)}>
                <ChevronRight />
              </Button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
