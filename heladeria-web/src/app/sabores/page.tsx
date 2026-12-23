import type { Metadata } from "next";
import { SaboresClient } from "./SaboresClient";

export const metadata: Metadata = { title: "Sabores | Rumba Habana" };

export default function SaboresPage() {
  return <SaboresClient />;
}
