import Link from "next/link";
import { Rumbin } from "@/components/brand/Rumbin";

export default function NotFound() {
  return (
    <div className="flex min-h-[70vh] items-center justify-center px-4 py-12">
      <div className="flex max-w-md flex-col items-center text-center">
        <Rumbin pose="sorpresa" alto={160} alt="Rumbín, sorprendido" className="h-40 w-auto" />
        <h1 className="mt-6 text-headline text-foreground">Esta página se derritió</h1>
        <p className="mt-3 text-muted-foreground">
          No encontramos lo que buscás: puede que el link esté mal o que la página se haya movido.
        </p>
        <Link
          href="/"
          className="mt-7 inline-flex h-11 items-center justify-center rounded-full bg-primary px-7 text-sm font-semibold text-primary-foreground transition-colors hover:bg-primary/90 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          Volver al inicio
        </Link>
      </div>
    </div>
  );
}
