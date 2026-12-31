"use client";

import { createContext, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { useQueryClient } from "@tanstack/react-query";
import type { UsuarioResponse } from "@/lib/types";
import { api } from "@/services/api";
import { formatearMinutos } from "@/lib/jornadas-utils";
import { isStaff } from "@/lib/utils";
import { toast } from "sonner";

interface AuthContextValue {
  user: UsuarioResponse | null;
  isAuthenticated: boolean;
  isReady: boolean;
  login: (email: string, password: string) => Promise<UsuarioResponse>;
  register: (email: string, password: string, telefono?: string) => Promise<void>;
  /** The person logs out: staff also end their work shift. */
  logout: () => void;
  refreshUser: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);
const TOKEN_KEY = "token";
const USER_KEY = "usuario";

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [user, setUser] = useState<UsuarioResponse | null>(null);
  const [isReady, setIsReady] = useState(false);

  useEffect(() => {
    const stored = localStorage.getItem(USER_KEY);
    const token = localStorage.getItem(TOKEN_KEY);
    if (stored) {
      try {
        // eslint-disable-next-line react-hooks/set-state-in-effect
        setUser(JSON.parse(stored));
        // The cached session is enough to start rendering and fetching right away;
        // the token is verified in the background below (a 401 logs the user out).
        if (token) setIsReady(true);
      } catch { /* ignore */ }
    }
    if (token) {
      api.auth.me()
        .then((u) => {
          setUser(u);
          localStorage.setItem(USER_KEY, JSON.stringify(u));
        })
        .catch(() => {
          localStorage.removeItem(TOKEN_KEY);
          localStorage.removeItem(USER_KEY);
          setUser(null);
        })
        .finally(() => setIsReady(true));
    } else {
      setIsReady(true);
    }
  }, []);

  const persist = (token: string | null, usuario: UsuarioResponse | null) => {
    try {
      if (token) localStorage.setItem(TOKEN_KEY, token);
      else localStorage.removeItem(TOKEN_KEY);
      if (usuario) localStorage.setItem(USER_KEY, JSON.stringify(usuario));
      else localStorage.removeItem(USER_KEY);
    } catch { /* ignore */ }
    setUser(usuario);
  };

  const login = async (email: string, password: string) => {
    const res = await api.auth.login(email, password);
    persist(res.token, res.usuario);
    return res.usuario;
  };

  const register = async (email: string, password: string, telefono?: string) => {
    const res = await api.auth.register({ email, password, telefono });
    persist(res.token, res.usuario);
  };

  const limpiarSesion = () => {
    queryClient.clear();
    persist(null, null);
  };

  const logout = () => {
    if (isStaff(user?.rol)) {
      // Sent before the token is erased; the screen does not wait for it.
      api.jornadas.salidaAlCerrarSesion()
        .then((j) => { if (j) toast.success(`Turno terminado · ${formatearMinutos(j.minutos)}`); })
        .catch(() => toast.error("Cerraste la sesión, pero no pudimos terminar tu turno. Ingresá de nuevo y tocá \"Terminar turno\".", { duration: 15_000 }));
    }
    limpiarSesion();
  };
  const refreshUser = async () => {
    try {
      const u = await api.auth.me();
      persist(localStorage.getItem(TOKEN_KEY), u);
    } catch {
      // Not chosen by the person (expired session, no connection): their work shift goes on.
      limpiarSesion();
    }
  };

  const value = useMemo<AuthContextValue>(
    () => ({ user, isAuthenticated: !!user, isReady, login, register, logout, refreshUser }),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [user, isReady],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used within AuthProvider");
  return ctx;
}
