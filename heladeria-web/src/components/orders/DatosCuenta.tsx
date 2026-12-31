"use client";

import { Copy } from "lucide-react";
import { toast } from "sonner";
import type { DatosTransferencia } from "@/lib/types";
import { Button } from "@/components/ui/button";

/** The shop's account, ready to copy. */
export function DatosCuenta({ datos }: { datos: DatosTransferencia }) {
  return (
    <dl className="space-y-1.5">
      {datos.alias && <Dato nombre="Alias" valor={datos.alias} copiable />}
      {datos.cbu && <Dato nombre="CBU" valor={datos.cbu} copiable />}
      {datos.titular && <Dato nombre="Titular" valor={datos.titular} />}
    </dl>
  );
}

function Dato({ nombre, valor, copiable = false }: { nombre: string; valor: string; copiable?: boolean }) {
  const copiar = async () => {
    try {
      await navigator.clipboard.writeText(valor);
      toast.success(`${nombre} copiado`);
    } catch {
      toast.error("No se pudo copiar. Mantené apretado el texto para copiarlo.");
    }
  };
  return (
    <div className="flex items-center justify-between gap-3">
      <div className="min-w-0">
        <dt className="text-xs text-muted-foreground">{nombre}</dt>
        <dd className="break-all font-semibold">{valor}</dd>
      </div>
      {copiable && (
        <Button type="button" variant="ghost" size="sm" onClick={copiar} aria-label={`Copiar ${nombre}`}>
          <Copy className="size-4" />
          Copiar
        </Button>
      )}
    </div>
  );
}
