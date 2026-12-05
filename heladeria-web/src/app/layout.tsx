import type { ReactNode } from "react";
import type { Metadata } from "next";
import { Playfair_Display, DM_Sans, Yellowtail } from "next/font/google";
import "./globals.css";
import { Providers } from "./providers";
import { PublicChrome } from "@/components/layout/PublicChrome";

const playfair = Playfair_Display({
  subsets: ["latin"],
  weight: ["400", "500", "600", "700"],
  variable: "--font-playfair-display",
});

const dmSans = DM_Sans({
  subsets: ["latin"],
  weight: ["300", "400", "500", "600", "700"],
  variable: "--font-dm-sans",
});

/** Solo logotipo y palabras de énfasis (manual, pág. 19). */
const yellowtail = Yellowtail({
  subsets: ["latin"],
  weight: "400",
  variable: "--font-yellowtail",
});

export const metadata: Metadata = {
  title: "Rumba Habana",
  description: "Rumba Habana — Helados artesanales, pedí online",
};

export default function RootLayout({ children }: { children: ReactNode }) {
  return (
    <html lang="es" suppressHydrationWarning className={`${playfair.variable} ${dmSans.variable} ${yellowtail.variable}`}>
      <body>
        <Providers>
          <div className="flex min-h-dvh flex-col"><PublicChrome>{children}</PublicChrome></div>
        </Providers>
      </body>
    </html>
  );
}
