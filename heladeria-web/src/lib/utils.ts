import { clsx, type ClassValue } from "clsx";
import { twMerge } from "tailwind-merge";

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs));
}

export function isStaff(rol?: string) {
  return rol === "ADMINISTRADOR" || rol === "CAJERO";
}

/** Landing page of the staff panel: cashiers start at the counter. */
export function staffHome(rol?: string) {
  return rol === "CAJERO" ? "/admin/mostrador" : "/admin";
}
