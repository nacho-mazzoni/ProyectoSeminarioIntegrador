"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { useAuth } from "@/context/auth-context";
import type { CartItem, ProductoResponse, SaborResponse } from "@/lib/types";
import { AVISO_ADICIONALES, buildAdicionalItem, buildCartItem, lineTotal, maximoLinea, quitarAdicionalesSueltos, separarAdicionales, sumarLineas, type AdicionalElegido } from "@/lib/cart-utils";
import { toast } from "sonner";
import { quitarComprados as sinComprados, type LineaComprada } from "@/lib/ultimo-pedido";

interface CartContextValue {
  items: CartItem[];
  itemCount: number;
  subtotal: number;
  deliveryFee: number;
  total: number;
  addItem: (product: ProductoResponse, quantity: number, sabores?: SaborResponse[], adicionales?: AdicionalElegido[]) => void;
  updateQuantity: (id: string, quantity: number) => void;
  removeItem: (id: string) => void;
  clear: () => void;
  /**
   * Takes out what was bought, keeping anything added afterwards. The browser's copy is already updated when it
   * returns, so leaving the page right after cannot bring the cart back. False = the cart is not loaded yet, try later.
   */
  quitarComprados: (comprados: LineaComprada[]) => boolean;
}

/** Cart is persisted per user: `rumba-habana-cart:<idUsuario>`. */
const STORAGE_KEY = "rumba-habana-cart";

const CartContext = createContext<CartContextValue | null>(null);

export function CartProvider({ children }: { children: ReactNode }) {
  const { user, isReady } = useAuth();
  // The key says whose cart is in memory: until it matches the current user nothing is written over the saved one.
  const [carrito, setCarrito] = useState<{ clave: string | null; items: CartItem[] }>({ clave: null, items: [] });
  const storageKey = `${STORAGE_KEY}:${user?.idUsuario ?? "anonimo"}`;
  const items = carrito.items;
  const cargado = carrito.clave === storageKey;
  const setItems = useCallback((cambio: (prev: CartItem[]) => CartItem[]) =>
    setCarrito((prev) => ({ ...prev, items: quitarAdicionalesSueltos(cambio(prev.items)) })), []);

  useEffect(() => {
    if (!isReady) return;
    let guardados: CartItem[] = [];
    try {
      const s = user ? localStorage.getItem(storageKey) : null;
      if (s) guardados = quitarAdicionalesSueltos(separarAdicionales(JSON.parse(s)));
    } catch { /* unreadable: start empty */ }
    // eslint-disable-next-line react-hooks/set-state-in-effect
    setCarrito({ clave: storageKey, items: guardados });
  }, [isReady, storageKey, user]);

  useEffect(() => {
    if (!isReady || !user || !cargado) return;
    try {
      localStorage.setItem(storageKey, JSON.stringify(items));
    } catch { /* ignore */ }
  }, [items, cargado, isReady, storageKey, user]);

  const addItem: CartContextValue["addItem"] = (product, quantity, sabores = [], adicionales = []) => {
    const nuevas = [
      buildCartItem(product, quantity, sabores),
      ...adicionales.map((e) => buildAdicionalItem(e.adicional, e.cantidad)),
    ];
    setItems((prev) => sumarLineas(prev, nuevas));
  };

  const updateQuantity: CartContextValue["updateQuantity"] = (id, quantity) => {
    if (quantity <= 0) {
      removeItem(id);
      return;
    }
    setItems((prev) => prev.map((i) => {
      if (i.id !== id) return i;
      return { ...i, quantity: Math.min(maximoLinea(i), quantity) };
    }));
  };

  const removeItem: CartContextValue["removeItem"] = (id) => {
    const quedan = items.filter((i) => i.id !== id);
    if (quitarAdicionalesSueltos(quedan) !== quedan) toast.info(`También sacamos los adicionales. ${AVISO_ADICIONALES}.`);
    setItems((prev) => prev.filter((i) => i.id !== id));
  };

  const clear = useCallback(() => {
    // Saved right now, not in the effect: the page may be left at once.
    try { if (user) localStorage.setItem(storageKey, "[]"); } catch { /* the state below still empties it */ }
    setItems(() => []);
  }, [storageKey, user, setItems]);

  const quitarComprados = useCallback((comprados: LineaComprada[]) => {
    if (!cargado) return false;
    try {
      const s = localStorage.getItem(storageKey);
      if (s) localStorage.setItem(storageKey, JSON.stringify(sinComprados(JSON.parse(s), comprados)));
    } catch { /* the state below still empties it */ }
    setItems((prev) => sinComprados(prev, comprados));
    return true;
  }, [cargado, storageKey, setItems]);

  const value = useMemo<CartContextValue>(() => {
    const subtotal = items.reduce((sum, i) => sum + lineTotal(i), 0);
    return {
      items,
      itemCount: items.reduce((sum, i) => sum + i.quantity, 0),
      subtotal,
      deliveryFee: 0,
      total: subtotal,
      addItem,
      updateQuantity,
      removeItem,
      clear,
      quitarComprados,
    };
    // They are renewed with the items, the only state they read.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [items, clear, quitarComprados]);

  return <CartContext.Provider value={value}>{children}</CartContext.Provider>;
}

export function useCart(): CartContextValue {
  const ctx = useContext(CartContext);
  if (!ctx) throw new Error("useCart must be used within CartProvider");
  return ctx;
}
