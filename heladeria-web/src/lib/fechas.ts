const ZONA = "America/Argentina/Buenos_Aires";
const DIA_MS = 86_400_000;

/** Day in Argentina as YYYY-MM-DD (toISOString is UTC: after 21 h it would already be tomorrow). */
export function fechaArgentina(diasAtras = 0, ahora = Date.now()): string {
  // Argentina has no daylight saving time: every day lasts 24 h. sv-SE formats as YYYY-MM-DD.
  return new Date(ahora - diasAtras * DIA_MS).toLocaleDateString("sv-SE", { timeZone: ZONA });
}

const HORA = new Intl.DateTimeFormat("es-AR", { timeZone: ZONA, hour: "2-digit", minute: "2-digit", hourCycle: "h23" });
const DIA = new Intl.DateTimeFormat("es-AR", { timeZone: ZONA, day: "2-digit", month: "2-digit" });

/** Heading of the current business day: it starts when the till opens and ends when it closes. */
export function tituloDelDia(apertura: string | null, cierre: string | null): { titulo: string; detalle: string } {
  if (!apertura) return { titulo: "Hoy", detalle: "Todavía no se abrió la caja" };
  const desde = new Date(apertura);
  if (!cierre) return { titulo: "Hoy", detalle: `Caja abierta desde el ${DIA.format(desde)} a las ${HORA.format(desde)}` };
  return { titulo: "Última caja", detalle: `${DIA.format(desde)}, de ${HORA.format(desde)} a ${HORA.format(new Date(cierre))}` };
}

/** Whole Argentine days, both included, as the instants the API expects, whatever the time zone of the device. */
export function rangoArgentina(desde: string, hasta: string): [string, string] {
  return [new Date(`${desde}T00:00:00.000-03:00`).toISOString(), new Date(`${hasta}T23:59:59.999-03:00`).toISOString()];
}
