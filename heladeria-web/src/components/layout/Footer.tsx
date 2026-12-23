import Link from "next/link";
import { Logo } from "@/components/brand/Logo";
import { PageContainer } from "@/components/shared/PageContainer";
import { LOCAL } from "@/lib/local";

export function Footer() {
  return (
    <footer className="mt-20 bg-primary text-primary-foreground">
      <div aria-hidden="true" className="toldo h-2.5" />
      <PageContainer className="py-14">
        <div className="grid gap-10 md:grid-cols-[1.4fr_1fr_1fr]">
          <div className="space-y-3">
            <Logo tamano="md" sobreOscuro />
            <p className="max-w-xs text-sm text-primary-foreground/70">
              {LOCAL.direccion}, {LOCAL.zona}
            </p>
          </div>

          <nav aria-label="Tienda" className="space-y-3 text-sm">
            <p className="font-semibold text-primary-foreground">Tienda</p>
            <ul className="space-y-2 text-primary-foreground/70">
              <li>
                <Link href="/catalog" className="transition-colors hover:text-primary-foreground">
                  Menú completo
                </Link>
              </li>
              <li>
                <Link href="/sabores" className="transition-colors hover:text-primary-foreground">
                  Sabores
                </Link>
              </li>
              <li>
                <Link href="/cart" className="transition-colors hover:text-primary-foreground">
                  Carrito
                </Link>
              </li>
              <li>
                <Link href="/orders" className="transition-colors hover:text-primary-foreground">
                  Mis pedidos
                </Link>
              </li>
            </ul>
          </nav>

          <nav aria-label="Cuenta" className="space-y-3 text-sm">
            <p className="font-semibold text-primary-foreground">Cuenta</p>
            <ul className="space-y-2 text-primary-foreground/70">
              <li>
                <Link href="/account" className="transition-colors hover:text-primary-foreground">
                  Perfil
                </Link>
              </li>
              <li>
                <Link href="/addresses" className="transition-colors hover:text-primary-foreground">
                  Direcciones
                </Link>
              </li>
              <li>
                <Link href="/login" className="transition-colors hover:text-primary-foreground">
                  Ingresar
                </Link>
              </li>
            </ul>
          </nav>
        </div>

        <div className="mt-10 flex flex-col items-center justify-between gap-3 border-t border-primary-foreground/20 pt-6 text-sm text-primary-foreground/60 sm:flex-row">
          <p>© {new Date().getFullYear()} Rumba Habana. Todos los derechos reservados.</p>
        </div>
      </PageContainer>
    </footer>
  );
}
