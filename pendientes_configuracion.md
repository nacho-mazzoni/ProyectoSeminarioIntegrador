# Pendientes de configuración — lo que necesito de vos

> Armado el 14 dic 2026 y revisado el 24 dic 2026 (versión 1.0.0). Todo lo que está acá lo tenés que hacer o
> decidir vos; lo demás ya funciona. Los **secretos** (contraseñas, tokens) los pegás vos en el `.env` de la raíz:
> nunca en el chat ni en el repo.

---

## 1. Para usar ahora (en local)

### 1.1 WhatsApp del local
- **Para qué:** muestra el botón gratis "Seguí tu pedido por WhatsApp" en "Mis pedidos".
- **Qué necesito:** el número de WhatsApp de la heladería (con código de área).
- **Dónde va:** `WHATSAPP_NUMERO_LOCAL` en `.env` (lo cargo yo).

### 1.1.b Cuenta para transferencias
- **Para qué:** ofrecer "Transferencia bancaria" en el checkout de la web.
- **Qué necesito:** alias o CBU y titular de la cuenta (y el WhatsApp de 1.1: sin los dos, la opción no aparece).
- **Dónde va:** `TRANSFERENCIA_ALIAS`, `TRANSFERENCIA_CBU` y `TRANSFERENCIA_TITULAR` en `.env`.

### 1.2 Botón "Tomar" en Telegram
- **Para qué:** que el staff tome un pedido desde el celular, sin entrar al panel.
- **Qué necesito:**
  1. La lista de emails del staff que pueden tomar pedidos (cuentas activas de admin o cajero).
  2. Que cada persona toque **"Tomar"** una vez en un aviso del grupo: el bot le responde con su id de Telegram.
     Pasame esos ids.
- **Dónde va:** `TELEGRAM_USUARIOS=idTelegram:email,idTelegram:email` en `.env` (lo cargo yo y reinicio la API).

### 1.3 El celular del local (sin código)
En Telegram, en el grupo de pedidos → **Notificaciones**:
- [ ] Sonido propio y fuerte.
- [ ] Prioridad alta.
- [ ] Que el grupo no esté silenciado.
- [ ] En Android: sacar a Telegram de la optimización de batería (si no, con el celular bloqueado los avisos
      pueden llegar tarde).

### 1.5 Pruebas a mano que quedaron
- [ ] Llega un pedido online mientras el cajero está cargando una venta en el mostrador: los atajos del POS
      tienen que seguir andando.
- [ ] Llega un aviso de Telegram con el celular bloqueado.
- [ ] **Facturación, Parte 1** (rama `feature/facturacion-arca`): en el mostrador, cobrar eligiendo "Factura" (F) y
      "Sin factura" (N); ver la columna "Factura" en la caja, "Facturar" una venta sin factura desde "Últimas ventas" y
      decidir un pedido online pagado desde su panel.
- [ ] **Facturación, Parte 2** (sin certificado de ARCA): cobrar con "Factura" muestra "Emitiendo…" y la bandeja
      `/admin/facturas` avisa "ARCA sin configurar" con la factura pendiente. Con el certificado de homologación
      (2.6): la factura sale con CAE, "Imprimir factura" (`I`) imprime el ticket de 80 mm con QR, y el QR abre la
      página de ARCA. Probar también una Factura A con un CUIT y cancelar un pedido facturado (nota de crédito).
- [ ] **Pagos en la web:** retiro, solo transferencia; delivery, transferencia o efectivo. El pop up muestra el alias real.
- [ ] **Fichaje:** "Empezar turno" y "Terminar turno" en la barra del cajero y del admin; en `/admin/personal`,
      ver las horas, corregir una jornada con motivo, cargar una a mano y bajar el CSV (abrirlo en Excel).

### 1.6 Datos de prueba en la base de Docker
Quedaron los pedidos **#17, #20, #21 y #22** y el cliente **prueba.telegram@rumba.test** (de las pruebas).
Decime si los borro o si los dejamos.

---

## 2. Para producción (los vemos en la sesión del deploy)

### 2.1 Decisiones
- [x] **Dónde se aloja:** un VPS en OVH (VPS-2). Falta contratarlo.
- [ ] **Dominio** (por ejemplo `rumbahabana.com.ar`). Hace falta para HTTPS.
- [ ] **Email del primer administrador** de producción (la base de producción arranca vacía, sin datos demo).
      La contraseña la ponés vos.

### 2.2 Email a clientes reales (Gmail, gratis)
1. Crear una cuenta de Gmail para la heladería (o usar una existente).
2. Activar la **verificación en 2 pasos**.
3. Generar una **contraseña de aplicación** (Cuenta de Google → Seguridad → Contraseñas de aplicaciones).
4. Pegarla vos en el `.env`, en `MAIL_PASSWORD=`, y pasarme solo el email. El resto lo completo yo
   (`MAIL_HOST=smtp.gmail.com`, `MAIL_PORT=587`, etc.; está explicado en `.env.example`).

### 2.3 Mercado Pago (apagado: cobra comisión; solo si el dueño acepta)
- [ ] Decisión del dueño. Si acepta: `PAGOS_MERCADO_PAGO_ONLINE=true` y volver a ofrecerlo en el checkout.
- [ ] Credenciales **de producción** (no las de prueba) de la cuenta de Mercado Pago de la heladería.
- [ ] **Obligatorio:** el secreto del webhook (`MP_WEBHOOK_SECRET`). Sin él no se valida la firma de los avisos de pago.
- [ ] Una compra real de monto chico, aprobada y otra rechazada: es lo único del cobro que nunca se probó de verdad.
- [ ] Quién revisa los pagos que llegan tarde: si alguien paga un pedido ya cancelado o rechazado, el sistema lo deja
      registrado pero **la devolución se hace a mano** en Mercado Pago.

### 2.4 Notificaciones push
No necesitás hacer nada: genero las claves de producción con `npm run vapid` cuando el sitio tenga HTTPS.

### 2.5 WhatsApp automático (opcional, puede tener costo)
Solo si más adelante lo querés: cuenta de Meta Business, un número dedicado y plantillas aprobadas por Meta
(`pedido_aceptado`, `pedido_listo`, `pedido_en_camino`, `pedido_cancelado`). Revisar los precios de Meta antes.
Mientras tanto, el aviso por WhatsApp manual desde el panel es gratis y ya funciona.

### 2.6 Facturación electrónica con ARCA (ya programada: falta conectarla)
- [ ] **CUIT** de la heladería (responsable inscripta) y acceso con **clave fiscal** para:
  1. Crear el **certificado de homologación** (pruebas) en "Administración de certificados digitales" y asociarlo
     al servicio `wsfe`. El certificado y la clave privada los guardás vos como archivos; nunca en el chat ni en el repo.
  2. Dar de alta un **punto de venta** nuevo del tipo "Factura electrónica – Web Services".
  3. Guardar el certificado y la clave como `secretos/arca/certificado.crt` y `secretos/arca/clave.key`, completar
     `ARCA_CUIT`, `ARCA_PUNTO_VENTA` y los datos fiscales (`ARCA_RAZON_SOCIAL`, `ARCA_DOMICILIO`,
     `ARCA_INGRESOS_BRUTOS`, `ARCA_INICIO_ACTIVIDADES`) en el `.env` y reiniciar el backend.
- [ ] **Confirmar con el contador** el tope desde el que hay que identificar al consumidor final
      (`ARCA_TOPE_CONSUMIDOR_FINAL`, hoy $10.000.000 de ejemplo) y que el IVA de todos los productos sea 21 %.
- [ ] **Consultar con el cliente** cómo quiere manejar las ventas chicas sin factura (en Argentina toda venta lleva
      comprobante; vender sin factura puede terminar en multa o clausura). Hoy el sistema lo permite y lo deja registrado.
- [ ] Para producción: certificado de producción, del mismo modo.

---

## 3. Otros pendientes (sin apuro)

- **Posible error a revisar:** cuando un admin marca como "Pagado" un pedido en efectivo, el pago sigue diciendo
  "pendiente" (en el detalle del pedido y en "Mis pedidos").
- **Fotos propias de los productos** (`heladeria-web/public/assets/productos/*.webp`).
- **Marca:** el isotipo en SVG y las poses 4, 8 y 9 de Rumbín (disfrutando, scooter, asomándose).
- **Cobro con QR de Mercado Pago en el mostrador** (quedó fuera de la fase del mostrador).

---

## Próxima sesión: deploy a producción

Para arrancar rápido, traé decidido lo del punto **2.1** (alojamiento, dominio y email del admin). Con eso armo:
la base de producción, la creación del primer administrador, HTTPS, las variables de entorno del servidor y la
verificación de que pedidos, pagos, emails, Telegram y push funcionen online.
