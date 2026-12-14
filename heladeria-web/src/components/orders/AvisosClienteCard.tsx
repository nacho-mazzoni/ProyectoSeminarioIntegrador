"use client";

import { useEffect, useState } from "react";
import Link from "next/link";
import { useQuery } from "@tanstack/react-query";
import { Bell, Mail, MessageCircle, Radio } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import { useAuth } from "@/context/auth-context";
import { activarPush, desactivarPush, estadoPush, pushSoportado, type EstadoPush } from "@/lib/push";
import { linkWhatsapp } from "@/lib/avisos-cliente";
import { Switch } from "@/components/ui/switch";
import { Button } from "@/components/ui/button";

/**
 * "¿Cómo te avisamos?" on /orders: live status, push on this device (if the site allows it),
 * e-mail (changed in /account) and, when the shop configured its number, a button to follow the
 * order by WhatsApp.
 */
export function AvisosClienteCard({ conectado, pedidoActivo }: { conectado: boolean; pedidoActivo?: number }) {
  const { user } = useAuth();
  const { data: config } = useQuery({ queryKey: ["avisos-config"], queryFn: api.avisos.config, staleTime: 30 * 60_000 });
  const [push, setPush] = useState<EstadoPush | null>(null);
  const [cambiando, setCambiando] = useState(false);
  const pushDisponible = !!config?.pushClavePublica && pushSoportado();

  useEffect(() => {
    if (!pushDisponible) return;
    let vigente = true;
    estadoPush().then((e) => { if (vigente) setPush(e); }).catch(() => { if (vigente) setPush("inactivo"); });
    return () => { vigente = false; };
  }, [pushDisponible]);

  const alternarPush = async (activar: boolean) => {
    if (!config?.pushClavePublica) return;
    setCambiando(true);
    try {
      if (activar) {
        await activarPush(config.pushClavePublica);
        toast.success("Listo: te avisamos en este dispositivo.");
      } else {
        await desactivarPush();
        toast.success("Notificaciones desactivadas en este dispositivo.");
      }
      setPush(await estadoPush());
    } catch (err) {
      toast.error(err instanceof Error ? err.message : "No se pudieron cambiar las notificaciones.");
      setPush(await estadoPush().catch(() => "inactivo" as const));
    } finally {
      setCambiando(false);
    }
  };

  return (
    <section className="mt-6 rounded-3xl border border-border bg-card p-5 shadow-soft" aria-labelledby="avisos-cliente">
      <h2 id="avisos-cliente" className="font-display text-lg font-semibold">¿Cómo te avisamos?</h2>
      <ul className="mt-3 space-y-3 text-sm">
        <li className="flex items-start gap-3">
          <Radio className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden />
          <span>
            {conectado ? "Esta página se actualiza sola cuando tu pedido avanza." : "Reconectando para mostrarte los cambios al instante…"}
          </span>
        </li>

        {pushDisponible && push !== null && (
          <li className="flex items-start gap-3">
            <Bell className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden />
            <div className="flex flex-1 items-center justify-between gap-3">
              <label htmlFor="push-switch" className="cursor-pointer">
                Notificaciones en este dispositivo
                {push === "bloqueado" && (
                  <span className="block text-xs text-muted-foreground">Están bloqueadas: habilitalas desde la configuración del navegador.</span>
                )}
              </label>
              <Switch
                id="push-switch"
                checked={push === "activo"}
                disabled={cambiando || push === "bloqueado"}
                onCheckedChange={alternarPush}
              />
            </div>
          </li>
        )}

        <li className="flex items-start gap-3">
          <Mail className="mt-0.5 size-4 shrink-0 text-primary" aria-hidden />
          <span>
            {user?.aceptaAvisosEmail === false
              ? "Los avisos por mail están apagados. "
              : <>Te avisamos por mail a <strong className="font-medium">{user?.email}</strong> cuando lo aceptemos y cuando esté listo. </>}
            <Link href="/account" className="font-medium text-primary underline underline-offset-2">Cambiar</Link>
          </span>
        </li>
      </ul>

      {config?.whatsappLocal && pedidoActivo && (
        <Button asChild variant="outline" className="mt-4 w-full rounded-full sm:w-auto">
          <a href={linkWhatsapp(config.whatsappLocal, `¡Hola! Quiero seguir mi pedido #${pedidoActivo}.`)} target="_blank" rel="noopener noreferrer">
            <MessageCircle className="size-4" />
            Seguí tu pedido por WhatsApp
          </a>
        </Button>
      )}
    </section>
  );
}
