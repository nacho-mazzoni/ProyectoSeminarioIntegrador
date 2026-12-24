// Carga el catálogo por la API del panel (mismas reglas que a mano). Se puede repetir: lo que ya existe se actualiza
// por nombre y no se borra nada. El stock solo se carga al crear, para no pisar lo que se fue vendiendo.
import { clave, leerCatalogo } from "./planillas.mjs";

export async function cargarCatalogo(api, carpeta, log = console.log) {
  const { datos, errores } = leerCatalogo(carpeta);
  if (errores.length) throw new Error(`No se cargó nada. Hay que corregir:\n  - ${errores.join("\n  - ")}`);
  if (!Object.values(datos).some((d) => d.length)) throw new Error(`No hay planillas con datos en ${carpeta}`);

  const existentes = async (ruta, campo) => new Map((await api("GET", ruta)).map((x) => [clave(x[campo]), x]));
  /** Crea o actualiza cada fila; devuelve lo que quedó, por nombre. */
  const guardar = async (planilla, ruta, campo, id, cuerpo, alCrear) => {
    const actuales = await existentes(ruta, campo);
    let nuevos = 0;
    for (const fila of datos[planilla]) {
      const k = clave(fila.nombre ?? fila.codigo);
      const actual = actuales.get(k);
      try {
        const res = actual ? await api("PUT", `${ruta}/${actual[id]}`, cuerpo(fila, actual)) : await api("POST", ruta, cuerpo(fila));
        if (!actual) { nuevos++; await alCrear?.(fila, res); }
        actuales.set(k, res);
      } catch (e) {
        throw new Error(`${fila.donde}: ${e.message}`);
      }
    }
    if (datos[planilla].length) log(`  ${planilla}: ${nuevos} nuevos, ${datos[planilla].length - nuevos} actualizados`);
    return actuales;
  };

  const categorias = await guardar("categorias", "/admin/categorias", "nombre", "idCategoria", (f) => ({ nombre: f.nombre, requiereSabores: f.elige_sabores }));

  const sabores = await guardar("sabores", "/admin/sabores", "nombre", "idSabor", (f, actual) => {
    const gramosPorBalde = f.gramos_balde ?? actual?.gramosPorBalde ?? 5000;
    return {
      nombre: f.nombre, gramosPorBalde, stockMinimoGramos: Math.round((f.minimo_baldes ?? 0) * gramosPorBalde),
      disponible: actual ? actual.disponible : true, color: f.color, conVetas: f.vetas, conFruta: f.fruta, conChips: f.chips,
    };
  }, async (f, creado) => {
    if (f.stock_baldes) await api("POST", `/admin/sabores/${creado.idSabor}/produccion`, { baldes: f.stock_baldes, motivo: "Stock inicial" });
  });

  await guardar("adicionales", "/admin/adicionales", "nombre", "idAdicional", (f, actual) => ({ nombre: f.nombre, precioExtra: f.precio, disponible: actual?.disponible ?? true }));
  await guardar("zonas", "/admin/zonas-envio", "nombreZona", "idZona", (f) => ({ nombreZona: f.nombre, costoEnvio: f.costo }));
  await guardar("promociones", "/admin/promociones", "codigo", "idPromocion", (f, actual) => ({
    codigo: f.codigo, descripcion: f.descripcion, porcDesc: f.descuento, activa: actual?.activa ?? true,
    fechaInicio: f.desde && `${f.desde}T00:00:00-03:00`, fechaFin: f.hasta && `${f.hasta}T23:59:59-03:00`,
  }));
  await guardar("productos", "/admin/productos", "nombre", "idProducto", (f, actual) => ({
    nombre: f.nombre, idCategoria: categorias.get(clave(f.categoria)).idCategoria, precioBase: f.precio,
    stockEnvases: actual ? actual.stockEnvases : f.stock, maxSabores: f.max_sabores ?? 0, gramosPorUnidad: f.gramos_pote,
    maxBochas: f.max_bochas, gramosPorBocha: f.gramos_bocha, precioPorBocha: f.precio_bocha_extra,
    idsSabor: f.sabores.map((s) => sabores.get(clave(s)).idSabor),
  }));
}
