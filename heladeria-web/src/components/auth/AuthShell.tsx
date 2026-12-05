"use client";

import Link from "next/link";
import { Logo } from "@/components/brand/Logo";
import { Rumbin } from "@/components/brand/Rumbin";
import type { ReactNode } from "react";
import { PageContainer } from "@/components/shared/PageContainer";

interface AuthShellProps {
  title: string;
  subtitle: string;
  children: ReactNode;
  footer: ReactNode;
}

export function AuthShell({ title, subtitle, children, footer }: AuthShellProps) {
  return (
    <PageContainer className="flex min-h-[70vh] items-center justify-center py-12">
      <div className="w-full max-w-md">
        <div className="mb-8 flex flex-col items-center text-center">
          <Link
            href="/"
            className="mb-6 rounded-lg focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
            aria-label="Rumba Habana, ir al inicio"
          >
            <Logo variante="vertical" tamano="md" alt="" priority />
          </Link>
          <h1 className="text-2xl font-semibold sm:text-3xl">{title}</h1>
          <p className="mt-2 text-muted-foreground">{subtitle}</p>
        </div>

        <div className="rounded-3xl border border-border bg-card p-6 shadow-card sm:p-8">
          {children}
        </div>

        <p className="mt-6 text-center text-sm text-muted-foreground">{footer}</p>
        <div className="mt-6 flex justify-center"><Rumbin pose="caminando" alto={96} className="h-24 w-auto" /></div>
      </div>
    </PageContainer>
  );
}
