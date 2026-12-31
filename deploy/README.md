# Despliegue a producción — Rumba Habana

Un solo servidor (VPS) con Docker: Caddy pone el HTTPS y reparte entre la tienda (Next.js) y la API
(Spring Boot). Postgres queda adentro, sin acceso desde Internet.

```
Internet ─443─► caddy ─┬─ https://DOMINIO/api/*  → backend (Spring Boot, perfil prod)
                       └─ https://DOMINIO/*      → frontend (Next.js)
                postgres (sin puertos publicados) ─► backup diario → fuera del servidor
```

| Archivo | Para qué |
|---|---|
| `docker-compose.prod.yml` (raíz) | Los cuatro servicios de producción |
| `deploy/Caddyfile` | HTTPS, `/api` → API, resto → tienda, `www` → dominio |
| `deploy/env.prod.example` | Plantilla del `.env` del servidor |
| `deploy/crear-admin.sh` | Crea un administrador (el panel no puede crearlos) |
| `deploy/backup.sh` / `deploy/restaurar.sh` | Copia diaria de la base y restauración |
| `deploy/actualizar.sh` | Publica la última versión de `main` |
| `deploy/calentar.js` | Visita las pantallas tras reiniciar (lo corre `actualizar.sh`) |

---

## 1. Qué contratar

- **VPS** con **Ubuntu 24.04 LTS**, **2 vCPU, 4 GB de RAM, 40 GB de disco** (Hetzner, DigitalOcean, Vultr…).
  Con 2 GB anda, pero compilar las imágenes en el servidor queda justo (por eso el paso de swap).
  La app tiene que estar **siempre prendida** (Telegram, avisos en vivo, vencimiento de pagos): no usar planes que
  "se duermen".
- **Dominio** (`.com.ar` en NIC Argentina o `.com`). El DNS puede quedar en Cloudflare (gratis).
- **Copias fuera del servidor** (recomendado): un bucket en Cloudflare R2 o Backblaze B2 (tienen nivel gratis).

## 2. Preparar el servidor (una sola vez)

Desde tu PC, con la IP que te dio el proveedor (al crear el VPS cargá tu clave SSH pública):

```bash
ssh root@IP_DEL_SERVIDOR
```

```bash
# Usuario propio (no trabajar como root)
adduser rumba
usermod -aG sudo rumba
rsync --archive --chown=rumba:rumba ~/.ssh /home/rumba

# SSH solo con clave y sin root
sed -i 's/^#\?PermitRootLogin.*/PermitRootLogin no/; s/^#\?PasswordAuthentication.*/PasswordAuthentication no/' /etc/ssh/sshd_config
systemctl restart ssh

# Firewall: SSH y web. (Los puertos que publica Docker saltean ufw: por eso en producción
# solo Caddy publica puertos.)
ufw allow OpenSSH
ufw allow 80/tcp
ufw allow 443/tcp
ufw allow 443/udp
ufw enable

# Actualizaciones de seguridad automáticas y hora de Argentina (para cron y los logs)
apt update && apt -y upgrade
apt -y install unattended-upgrades git
timedatectl set-timezone America/Argentina/Buenos_Aires

# Swap de 2 GB (evita quedarse sin memoria al compilar)
fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
echo '/swapfile none swap sw 0 0' >> /etc/fstab

# Docker (repositorio oficial)
curl -fsSL https://get.docker.com | sh
usermod -aG docker rumba
```

Salí y volvé a entrar como `rumba` (`ssh rumba@IP_DEL_SERVIDOR`). Desde acá, todo como `rumba`.

## 3. DNS

En el panel del dominio (o en Cloudflare), dos registros **A** a la IP del servidor:

| Tipo | Nombre | Valor |
|---|---|---|
| A | `@` (el dominio) | IP del servidor |
| A | `www` | IP del servidor |

Si usás Cloudflare, dejalos en **"DNS only"** (nube gris) al principio: Caddy saca los certificados solo y la
API ve la IP real de cada cliente (la usa para limitar intentos de login).

**¿Todavía sin dominio?** Se puede probar todo con `DOMINIO=203-0-113-10.sslip.io` (tu IP con guiones):
ese nombre apunta solo a la IP y Caddy le saca certificado. Cuando tengas el dominio cambiás `DOMINIO` y
reconstruís el frontend (paso 8).

## 4. Código y variables

```bash
git clone https://github.com/nacho-mazzoni/ProyectoSeminarioIntegrador.git rumba
cd rumba
cp deploy/env.prod.example .env
chmod 600 .env
nano .env
```

Mínimo para arrancar: `DOMINIO`, `POSTGRES_PASSWORD` (`openssl rand -hex 24`) y `JWT_SECRET`
(`openssl rand -hex 32`). El resto (Mercado Pago, Gmail, Telegram, push, WhatsApp) se puede completar después;
lo que queda vacío simplemente no se usa. Las claves **push** se generan en tu PC con `npm run vapid`
(en `heladeria-web`) y se pegan en el `.env` del servidor. Usá un par nuevo para producción.

> Si el repo es privado y `git clone` pide usuario, creá en GitHub un *fine-grained token* de solo lectura para
> este repo, o una *deploy key* SSH.

## 5. Primer arranque

```bash
chmod +x deploy/*.sh

# 1) Base + esquema + primer administrador (la primera vez compila la API: unos minutos)
./deploy/crear-admin.sh

# 2) Todo lo demás
docker compose up -d --build
docker compose ps
docker compose logs -f caddy     # tiene que decir "certificate obtained successfully"
docker compose exec -T frontend node - < deploy/calentar.js   # la primera visita ya sale rápida
```

La base de producción arranca **vacía** (sin datos de demo): solo las tablas y los roles. Entrá a
`https://DOMINIO/login` con el administrador y cargá categorías, productos, sabores, adicionales y zonas desde
el backoffice. Los cajeros se crean desde **Usuarios**.

## 6. Copias de seguridad

```bash
./deploy/backup.sh               # probala una vez a mano
crontab -e
```

Agregá (todos los días a las 4:00, hora de Argentina):

```
0 4 * * * cd /home/rumba/rumba && BACKUP_REMOTO=r2:rumba-backups ./deploy/backup.sh >> /home/rumba/backup.log 2>&1
```

- Se guardan 14 días en `~/backups-rumba`. **Una copia que solo está en el servidor no sirve si se rompe el
  servidor:** configurá `rclone` (`sudo apt install rclone && rclone config`, con un bucket de R2 o B2) y usá
  `BACKUP_REMOTO`. Si todavía no, sacá `BACKUP_REMOTO=...` de la línea.
- Además, activá las copias automáticas del proveedor del VPS si las ofrece (suelen costar ~20 % del plan).
- **Restaurar:** `./deploy/restaurar.sh ~/backups-rumba/rumba_AAAAMMDD_HHMMSS.dump` (pide confirmación y antes
  copia lo que hay). Probalo alguna vez: un backup que nunca se restauró no está probado.

## 7. Servicios externos (cuando el sitio ya tiene HTTPS)

- **Mercado Pago** (apagado; solo si se activa con `PAGOS_MERCADO_PAGO_ONLINE=true`): en el panel de la aplicación de **producción**, Webhooks → URL
  `https://DOMINIO/api/pagos/notificacion`, evento **Pagos**. Copiá la clave secreta a `MP_WEBHOOK_SECRET`
  (**obligatorio antes de abrir**: sin ella no se valida quién manda los avisos de pago).
  `MP_ACCESS_TOKEN` es el *access token* de producción (empieza con `APP_USR-`).
- **Gmail:** `MAIL_USERNAME` = la cuenta, `MAIL_PASSWORD` = la contraseña de aplicación, `MAIL_FROM` con la
  misma cuenta.
- **Telegram:** conviene un **bot nuevo para producción** (@BotFather) en el grupo del local. Un bot no puede
  leer sus botones desde dos lugares a la vez: si producción usara el bot de las pruebas, cada vez que prendas la
  API en tu PC se pelearían por el botón "Tomar".
- **ARCA (facturación electrónica):** opcional y se puede dejar para después. Sin CUIT, punto de venta y
  certificado no emite nada: las facturas pedidas quedan pendientes en `/admin/facturas` ("ARCA sin configurar").
  Para conectarla (pasos de ARCA en `pendientes_configuracion.md`, 2.6):
  1. Subí el certificado y la clave **desde tu PC** (nunca por el chat ni por git):
     `ssh rumba@IP "mkdir -p ~/rumba/secretos/arca" && scp certificado.crt clave.key rumba@IP:rumba/secretos/arca/`
     y en el servidor `chmod 600 ~/rumba/secretos/arca/*`.
  2. Completá en el `.env` `ARCA_CUIT`, `ARCA_PUNTO_VENTA` y los datos fiscales (`ARCA_RAZON_SOCIAL`,
     `ARCA_DOMICILIO`, `ARCA_INGRESOS_BRUTOS`, `ARCA_INICIO_ACTIVIDADES`).
  3. **Primero `ARCA_AMBIENTE=homologacion`** (con el certificado de pruebas, sin validez fiscal). Recién cuando
     una factura de prueba salga con CAE y el QR abra la página de ARCA, pasá a `produccion` con el certificado
     y el punto de venta de producción.
- Después de tocar el `.env`: `docker compose up -d backend` (solo reinicia la API).

## 8. Día a día

| Qué | Comando |
|---|---|
| Publicar lo último de `main` | `./deploy/actualizar.sh` (hace backup, compila, reinicia y deja las pantallas listas) |
| Ver estado | `docker compose ps` |
| Ver logs de la API | `docker compose logs -f --tail=200 backend` |
| Reiniciar la API (tras cambiar `.env`) | `docker compose up -d backend` |
| Cambió `DOMINIO` | `docker compose up -d --build frontend backend caddy` |
| Otro administrador | `./deploy/crear-admin.sh` |
| Entrar a la base | `docker compose exec postgres psql -U rumba heladeria` |

Las migraciones nuevas (`V<n>__...sql`) se aplican solas al arrancar la API. Una migración que falla deja la API
sin arrancar: los logs lo dicen y el backup previo está en `~/backups-rumba`.

## 9. Verificación después del primer deploy

- [ ] `https://DOMINIO` abre la tienda con candado; `http://` y `www.` redirigen.
- [ ] Login del administrador y del cajero; el cajero entra al mostrador.
- [ ] Venta de mostrador con turno de caja abierto, y el cierre de caja.
- [ ] Un cliente se registra y compra para retirar: la ventana muestra el **alias real**; al tocar "Ya transferí" suena
      la banda en el backoffice y llega el Telegram.
- [ ] Un delivery en efectivo suma a la caja al tocar "Entregar y cobrar".
- [ ] Tomar el pedido: al cliente le llega el mail y lo ve en vivo en "Mis pedidos".
- [ ] Activar notificaciones push en "Mis pedidos" (desde el celular) y recibir una.
- [ ] Una venta hecha después de las 21 h figura en el día de hoy en la caja.
- [ ] Fichaje: "Empezar turno" y "Terminar turno" funcionan y las horas aparecen en `/admin/personal`.
- [ ] Facturación: al cobrar con "Factura" la venta queda en `/admin/facturas` (con CAE si ARCA está conectada,
      pendiente si no).
- [ ] Antes de abrir al público: borrar o desactivar cualquier dato de prueba que hayas cargado.
- [ ] `./deploy/backup.sh` deja la copia (y la sube, si configuraste `BACKUP_REMOTO`).
