// Genera el par de claves VAPID para las notificaciones push (plan_avisos_cliente.md, fase 4).
// Uso: npm run vapid  → copiá las dos líneas al .env de la raíz y reconstruí el backend.
// La clave privada no va nunca al repo; si la cambiás, los navegadores se vuelven a suscribir solos.
import { generateKeyPairSync } from "node:crypto";

const { publicKey, privateKey } = generateKeyPairSync("ec", { namedCurve: "prime256v1" });
const pub = publicKey.export({ format: "jwk" });
const priv = privateKey.export({ format: "jwk" });

const b64url = (buf) => Buffer.from(buf).toString("base64url");
const punto = Buffer.concat([Buffer.from([4]), Buffer.from(pub.x, "base64url"), Buffer.from(pub.y, "base64url")]);

console.log(`VAPID_PUBLIC_KEY=${b64url(punto)}`);
console.log(`VAPID_PRIVATE_KEY=${priv.d}`);
