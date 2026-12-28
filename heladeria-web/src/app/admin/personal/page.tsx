"use client";

import { useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Download, Pencil, Plus } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import { useAuth } from "@/context/auth-context";
import {
  aInputLocal,
  deInputLocal,
  formatearMinutos,
  jornadasACsv,
  resumenPorPersona,
} from "@/lib/jornadas-utils";
import type { JornadaResponse } from "@/lib/types";
import { DataTable, type Columna } from "@/components/admin/DataTable";
import { StatusBadge } from "@/components/shared/StatusBadge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Textarea } from "@/components/ui/textarea";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { cn } from "@/lib/utils";

const iso = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
const fechaHora = (s: string) => new Date(s).toLocaleString("es-AR", { weekday: "short", day: "2-digit", month: "2-digit", hour: "2-digit", minute: "2-digit" });
const hora = (s: string) => new Date(s).toLocaleTimeString("es-AR", { hour: "2-digit", minute: "2-digit" });

type Periodo = "semana" | "quincena" | "mes" | "mesAnterior";

function rango(p: Periodo): { desde: string; hasta: string } {
  const hoy = new Date();
  if (p === "semana") {
    const lunes = new Date(hoy.getFullYear(), hoy.getMonth(), hoy.getDate() - ((hoy.getDay() + 6) % 7));
    return { desde: iso(lunes), hasta: iso(hoy) };
  }
  if (p === "quincena") {
    const dia = hoy.getDate() <= 15 ? 1 : 16;
    return { desde: iso(new Date(hoy.getFullYear(), hoy.getMonth(), dia)), hasta: iso(hoy) };
  }
  if (p === "mes") return { desde: iso(new Date(hoy.getFullYear(), hoy.getMonth(), 1)), hasta: iso(hoy) };
  return { desde: iso(new Date(hoy.getFullYear(), hoy.getMonth() - 1, 1)), hasta: iso(new Date(hoy.getFullYear(), hoy.getMonth(), 0)) };
}

const PERIODOS: { valor: Periodo; etiqueta: string }[] = [
  { valor: "semana", etiqueta: "Esta semana" },
  { valor: "quincena", etiqueta: "Quincena" },
  { valor: "mes", etiqueta: "Este mes" },
  { valor: "mesAnterior", etiqueta: "Mes anterior" },
];

interface Edicion {
  jornada: JornadaResponse | null; // null = manual entry
  idUsuario: string;
  entrada: string;
  salida: string;
  motivo: string;
}

/**
 * Staff hours (administrators): hours per person in a period, every clock-in/out, corrections with a
 * reason (the clocked times are kept) and CSV export. Periods count on the day they started.
 */
export default function PersonalPage() {
  const { isReady, isAuthenticated } = useAuth();
  const enabled = isReady && isAuthenticated;
  const qc = useQueryClient();
  const [{ desde, hasta }, setRango] = useState(() => rango("semana"));
  const [persona, setPersona] = useState<number | null>(null);
  const [edicion, setEdicion] = useState<Edicion | null>(null);

  const jornadas = useQuery({
    queryKey: ["jornadas", desde, hasta],
    queryFn: () => api.jornadas.listar(desde, hasta),
    enabled,
    refetchInterval: 60_000,
  });
  const usuarios = useQuery({ queryKey: ["admin-users"], queryFn: api.admin.usuarios.listar, enabled });
  const personal = (usuarios.data ?? []).filter((u) => u.activo && /^(cajero|administrador)$/i.test(u.rol));

  const resumen = useMemo(() => resumenPorPersona(jornadas.data ?? []), [jornadas.data]);
  const filas = (jornadas.data ?? []).filter((j) => persona === null || j.idUsuario === persona);
  const totalMinutos = resumen.reduce((acc, r) => acc + r.minutos, 0);
  const aRevisar = (jornadas.data ?? []).filter((j) => j.aRevisar).length;

  const guardar = useMutation({
    mutationFn: (e: Edicion) => {
      const entrada = deInputLocal(e.entrada);
      if (!entrada) throw new Error("Indicá la hora de entrada");
      const data = { entrada, salida: deInputLocal(e.salida), motivo: e.motivo.trim() };
      return e.jornada
        ? api.jornadas.corregir(e.jornada.idJornada, data)
        : api.jornadas.cargar({ ...data, idUsuario: Number(e.idUsuario) });
    },
    onSuccess: (_, e) => {
      toast.success(e.jornada ? "Jornada corregida" : "Jornada cargada");
      setEdicion(null);
      qc.invalidateQueries({ queryKey: ["jornadas"] });
      qc.invalidateQueries({ queryKey: ["jornada-actual"] });
    },
    onError: (err) => toast.error(err instanceof Error ? err.message : "No se pudo guardar"),
  });

  const descargar = () => {
    const blob = new Blob([jornadasACsv(filas)], { type: "text/csv;charset=utf-8" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `horas-personal_${desde}_${hasta}.csv`;
    a.click();
    URL.revokeObjectURL(url);
  };

  const columnas: Columna<JornadaResponse>[] = [
    { id: "persona", header: "Persona", cell: (j) => <span className="text-sm">{j.usuario}</span>, orden: (j) => j.usuario },
    { id: "entrada", header: "Entrada", cell: (j) => <span className="tabular-nums">{fechaHora(j.entrada)}</span>, orden: (j) => j.entrada },
    {
      id: "salida",
      header: "Salida",
      cell: (j) => (j.abierta ? <StatusBadge tono="curso">En turno</StatusBadge> : <span className="tabular-nums">{hora(j.salida!)}</span>),
      orden: (j) => j.salida ?? "9999",
    },
    { id: "horas", header: "Horas", cell: (j) => <span className="tabular-nums">{formatearMinutos(j.minutos)}</span>, orden: (j) => j.minutos, align: "right" },
    {
      id: "estado",
      header: "Notas",
      cell: (j) => (
        <span className="flex flex-wrap items-center gap-1">
          {j.aRevisar && <StatusBadge tono="pendiente">A revisar</StatusBadge>}
          {j.manual && <StatusBadge tono="neutro">Cargada a mano</StatusBadge>}
          {j.editadaPor && !j.manual && <StatusBadge tono="neutro">Corregida</StatusBadge>}
          {j.motivoEdicion && (
            <span className="line-clamp-1 max-w-56 text-xs text-muted-foreground" title={`${j.editadaPor}: ${j.motivoEdicion}${j.entradaOriginal ? ` · marcó ${hora(j.entradaOriginal)}–${j.salidaOriginal ? hora(j.salidaOriginal) : "sin salida"}` : ""}`}>
              {j.motivoEdicion}
            </span>
          )}
        </span>
      ),
      ocultarDebajo: "md",
    },
    {
      id: "editar",
      header: <span className="sr-only">Corregir</span>,
      cell: (j) => (
        <Button
          variant="ghost"
          size="sm"
          aria-label={`Corregir jornada de ${j.usuario}`}
          onClick={() => setEdicion({ jornada: j, idUsuario: String(j.idUsuario), entrada: aInputLocal(j.entrada), salida: aInputLocal(j.salida), motivo: "" })}
        >
          <Pencil />
        </Button>
      ),
      align: "right",
    },
  ];

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-title">Personal</h2>
          <p className="text-sm text-muted-foreground">Horas trabajadas según la entrada y salida que marca cada persona.</p>
        </div>
        <div className="flex gap-2">
          <Button variant="outline" onClick={descargar} disabled={filas.length === 0}>
            <Download />
            CSV
          </Button>
          <Button onClick={() => setEdicion({ jornada: null, idUsuario: "", entrada: "", salida: "", motivo: "" })}>
            <Plus />
            Cargar jornada
          </Button>
        </div>
      </div>

      <div className="flex flex-wrap items-end gap-2">
        <div className="flex rounded-md border border-border p-0.5">
          {PERIODOS.map((p) => {
            const r = rango(p.valor);
            const activo = r.desde === desde && r.hasta === hasta;
            return (
              <button
                key={p.valor}
                type="button"
                aria-pressed={activo}
                onClick={() => setRango(r)}
                className={cn("rounded px-2.5 py-1 text-xs font-medium pointer-coarse:min-h-10 pointer-coarse:px-3 pointer-coarse:text-sm", activo ? "bg-primary text-primary-foreground" : "text-muted-foreground hover:text-foreground")}
              >
                {p.etiqueta}
              </button>
            );
          })}
        </div>
        <label className="text-xs text-muted-foreground">
          Desde
          <input type="date" value={desde} max={hasta} onChange={(e) => setRango({ desde: e.target.value, hasta })} className="ml-1 h-8 rounded-md border border-input bg-background px-2 text-sm text-foreground" />
        </label>
        <label className="text-xs text-muted-foreground">
          Hasta
          <input type="date" value={hasta} min={desde} onChange={(e) => setRango({ desde, hasta: e.target.value })} className="ml-1 h-8 rounded-md border border-input bg-background px-2 text-sm text-foreground" />
        </label>
      </div>

      <section aria-label="Horas por persona" className="grid gap-2 sm:grid-cols-2 lg:grid-cols-4">
        <button
          type="button"
          aria-pressed={persona === null}
          onClick={() => setPersona(null)}
          className={cn("rounded-lg border bg-card p-3 text-left", persona === null ? "border-primary ring-1 ring-primary" : "border-border hover:bg-secondary/40")}
        >
          <p className="text-xs text-muted-foreground">Todo el personal</p>
          <p className="text-xl font-semibold tabular-nums">{formatearMinutos(totalMinutos)}</p>
          <p className="text-xs text-muted-foreground">
            {(jornadas.data ?? []).length} jornadas{aRevisar > 0 && ` · ${aRevisar} a revisar`}
          </p>
        </button>
        {resumen.map((r) => (
          <button
            key={r.idUsuario}
            type="button"
            aria-pressed={persona === r.idUsuario}
            onClick={() => setPersona(persona === r.idUsuario ? null : r.idUsuario)}
            className={cn("rounded-lg border bg-card p-3 text-left", persona === r.idUsuario ? "border-primary ring-1 ring-primary" : "border-border hover:bg-secondary/40")}
          >
            <p className="truncate text-xs text-muted-foreground">{r.usuario}</p>
            <p className="text-xl font-semibold tabular-nums">{formatearMinutos(r.minutos)}</p>
            <p className="text-xs text-muted-foreground">
              {r.dias} {r.dias === 1 ? "día" : "días"} · {r.jornadas} {r.jornadas === 1 ? "jornada" : "jornadas"}
              {r.abierta && " · en turno"}
              {r.aRevisar > 0 && ` · ${r.aRevisar} a revisar`}
            </p>
          </button>
        ))}
      </section>

      <DataTable
        columnas={columnas}
        datos={filas}
        cargando={jornadas.isLoading}
        idFila={(j) => j.idJornada}
        textoBusqueda={(j) => `${j.usuario} ${j.motivoEdicion ?? ""}`}
        placeholderBusqueda="Buscar persona…"
        ordenInicial={{ columna: "entrada", asc: false }}
        claseFila={(j) => (j.aRevisar ? "bg-dorado/15" : undefined)}
        vacio={<p className="p-6 text-center text-sm text-muted-foreground">Nadie marcó entrada en este período.</p>}
      />

      <Dialog open={!!edicion} onOpenChange={(o) => !o && setEdicion(null)}>
        {edicion && (
          <DialogContent className="max-w-md">
            <form
              className="space-y-4"
              onSubmit={(e) => {
                e.preventDefault();
                guardar.mutate(edicion);
              }}
            >
              <DialogHeader>
                <DialogTitle>{edicion.jornada ? "Corregir jornada" : "Cargar jornada"}</DialogTitle>
                <DialogDescription>
                  {edicion.jornada
                    ? `${edicion.jornada.usuario}. Queda registrado quién la corrigió, por qué y lo que había marcado.`
                    : "Para alguien que trabajó y no marcó en el sistema. Queda registrada como cargada a mano."}
                </DialogDescription>
              </DialogHeader>
              {!edicion.jornada && (
                <div className="space-y-1">
                  <Label htmlFor="jornada-persona">Persona</Label>
                  <select
                    id="jornada-persona"
                    required
                    value={edicion.idUsuario}
                    onChange={(e) => setEdicion({ ...edicion, idUsuario: e.target.value })}
                    className="h-9 w-full rounded-md border border-input bg-background px-2 text-sm"
                  >
                    <option value="" disabled>Elegí a la persona</option>
                    {personal.map((u) => <option key={u.idUsuario} value={u.idUsuario}>{u.email}</option>)}
                  </select>
                </div>
              )}
              <div className="grid grid-cols-2 gap-2">
                <div className="space-y-1">
                  <Label htmlFor="jornada-entrada">Entrada</Label>
                  <Input id="jornada-entrada" type="datetime-local" required value={edicion.entrada} onChange={(e) => setEdicion({ ...edicion, entrada: e.target.value })} />
                </div>
                <div className="space-y-1">
                  <Label htmlFor="jornada-salida">Salida</Label>
                  <Input
                    id="jornada-salida"
                    type="datetime-local"
                    required={!edicion.jornada}
                    value={edicion.salida}
                    onChange={(e) => setEdicion({ ...edicion, salida: e.target.value })}
                  />
                </div>
              </div>
              {edicion.jornada && !edicion.salida && <p className="text-xs text-muted-foreground">Sin salida la jornada sigue abierta.</p>}
              <div className="space-y-1">
                <Label htmlFor="jornada-motivo">Motivo</Label>
                <Textarea
                  id="jornada-motivo"
                  required
                  maxLength={300}
                  rows={2}
                  placeholder="Ej.: se olvidó de marcar la salida"
                  value={edicion.motivo}
                  onChange={(e) => setEdicion({ ...edicion, motivo: e.target.value })}
                />
              </div>
              <DialogFooter>
                <Button type="button" variant="outline" onClick={() => setEdicion(null)}>Cancelar</Button>
                <Button type="submit" loading={guardar.isPending}>Guardar</Button>
              </DialogFooter>
            </form>
          </DialogContent>
        )}
      </Dialog>
    </div>
  );
}
