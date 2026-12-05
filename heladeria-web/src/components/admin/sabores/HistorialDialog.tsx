"use client";

import { useState } from "react";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { ChevronLeft, ChevronRight } from "lucide-react";
import { api } from "@/services/api";
import type { SaborResponse } from "@/lib/types";
import { ETIQUETA_MOVIMIENTO, formatBaldes, formatGramos } from "@/lib/stock-utils";
import { cn } from "@/lib/utils";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import {
  Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle,
} from "@/components/ui/dialog";
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from "@/components/ui/table";

const TAMANIO = 10;

export function HistorialDialog({
  sabor, onOpenChange,
}: {
  sabor: SaborResponse | null;
  onOpenChange: (open: boolean) => void;
}) {
  const [pagina, setPagina] = useState(0);
  const idSabor = sabor?.idSabor;

  const { data, isLoading, error } = useQuery({
    queryKey: ["admin-sabor-movimientos", idSabor, pagina],
    queryFn: () => api.admin.sabores.movimientos(idSabor!, pagina, TAMANIO),
    enabled: idSabor !== undefined,
    placeholderData: keepPreviousData,
  });

  const cerrar = (abierto: boolean) => {
    if (!abierto) setPagina(0);
    onOpenChange(abierto);
  };

  return (
    <Dialog open={sabor !== null} onOpenChange={cerrar}>
      <DialogContent className="sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>Historial{sabor ? `: ${sabor.nombre}` : ""}</DialogTitle>
          <DialogDescription>Producción, ventas, cancelaciones, ajustes y mermas, del más reciente al más antiguo.</DialogDescription>
        </DialogHeader>
        {isLoading ? (
          <div className="space-y-3">{Array.from({ length: 4 }).map((_, i) => <Skeleton key={i} className="h-9 w-full" />)}</div>
        ) : error ? (
          <p className="text-sm text-destructive">No se pudo cargar el historial: {error.message}</p>
        ) : !data || data.contenido.length === 0 ? (
          <p className="py-8 text-center text-sm text-muted-foreground">Todavía no hay movimientos para este sabor.</p>
        ) : (
          <>
            <div className="max-h-[50vh] overflow-auto rounded-xl border border-border">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead>Fecha</TableHead>
                    <TableHead>Tipo</TableHead>
                    <TableHead className="text-right">Cantidad</TableHead>
                    <TableHead>Detalle</TableHead>
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {data.contenido.map((m) => (
                    <TableRow key={m.idMovimiento}>
                      <TableCell className="whitespace-nowrap text-sm text-muted-foreground">
                        {new Date(m.fecha).toLocaleString("es-AR", { dateStyle: "short", timeStyle: "short" })}
                      </TableCell>
                      <TableCell className="font-medium">{ETIQUETA_MOVIMIENTO[m.tipo]}</TableCell>
                      <TableCell className={cn("whitespace-nowrap text-right", m.gramos < 0 ? "text-destructive" : "text-foreground")}>
                        {sabor && formatBaldes(m.gramos, sabor.gramosPorBalde, true)}
                        <span className="block text-xs text-muted-foreground">{formatGramos(m.gramos, true)}</span>
                      </TableCell>
                      <TableCell className="text-sm text-muted-foreground">
                        {m.idPedido != null && (
                          <Link href={`/admin/pedidos/${m.idPedido}`} className="font-medium text-primary underline-offset-2 hover:underline">
                            Pedido #{m.idPedido}
                          </Link>
                        )}
                        {m.motivo && <span className="block">{m.motivo}</span>}
                        {m.usuario && <span className="block text-xs">{m.usuario}</span>}
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
            <div className="flex items-center justify-between text-sm text-muted-foreground">
              <span>{data.total} movimientos · página {data.pagina + 1} de {Math.max(data.totalPaginas, 1)}</span>
              <div className="flex gap-2">
                <Button variant="outline" size="sm" className="rounded-full" disabled={pagina === 0} onClick={() => setPagina((p) => p - 1)}>
                  <ChevronLeft className="size-4" /> Anterior
                </Button>
                <Button variant="outline" size="sm" className="rounded-full" disabled={pagina + 1 >= data.totalPaginas} onClick={() => setPagina((p) => p + 1)}>
                  Siguiente <ChevronRight className="size-4" />
                </Button>
              </div>
            </div>
          </>
        )}
      </DialogContent>
    </Dialog>
  );
}
