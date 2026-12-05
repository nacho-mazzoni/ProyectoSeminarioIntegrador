"use client";

import { useEffect, useMemo, useState } from "react";
import { useRouter } from "next/navigation";
import { Package } from "lucide-react";
import { useAuth } from "@/context/auth-context";
import { linksPara } from "@/components/admin/nav";
import {
  CommandDialog,
  CommandEmpty,
  CommandGroup,
  CommandInput,
  CommandItem,
  CommandList,
} from "@/components/ui/command";
import { DialogDescription, DialogTitle } from "@/components/ui/dialog";

interface CommandPaletteProps {
  open: boolean;
  onOpenChange: (open: boolean) => void;
}

/** Ctrl K: salta a cualquier sección o busca un pedido por su número de seguimiento. */
export function CommandPalette({ open, onOpenChange }: CommandPaletteProps) {
  const router = useRouter();
  const { user } = useAuth();
  const [texto, setTexto] = useState("");
  const links = useMemo(() => linksPara(user?.rol), [user?.rol]);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect
    if (!open) setTexto("");
  }, [open]);

  const ir = (href: string) => {
    onOpenChange(false);
    router.push(href);
  };

  const consulta = texto.trim();
  return (
    <CommandDialog open={open} onOpenChange={onOpenChange}>
      <DialogTitle className="sr-only">Buscar o ir a</DialogTitle>
      <DialogDescription className="sr-only">Escribí una sección o un número de pedido.</DialogDescription>
      <CommandInput value={texto} onValueChange={setTexto} placeholder="Ir a una sección o buscar un pedido…" />
      <CommandList>
        <CommandEmpty>Nada para mostrar.</CommandEmpty>
        {consulta.length >= 3 && (
          <CommandGroup heading="Pedidos">
            <CommandItem value={`pedido ${consulta}`} onSelect={() => ir(`/admin/pedidos?q=${encodeURIComponent(consulta)}`)}>
              <Package className="mr-2 size-4" />
              Buscar el pedido «{consulta}»
            </CommandItem>
          </CommandGroup>
        )}
        <CommandGroup heading="Ir a">
          {links.map((l) => (
            <CommandItem key={l.href} value={`${l.label} ${l.keywords ?? ""}`} onSelect={() => ir(l.href)}>
              <l.icon className="mr-2 size-4" />
              {l.label}
            </CommandItem>
          ))}
        </CommandGroup>
      </CommandList>
    </CommandDialog>
  );
}
