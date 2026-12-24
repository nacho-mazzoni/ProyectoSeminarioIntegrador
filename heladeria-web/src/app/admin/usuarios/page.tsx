"use client";

import { useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { AlertCircle, Pencil, Plus, ShieldCheck, Users } from "lucide-react";
import { toast } from "sonner";
import { api } from "@/services/api";
import { ApiError } from "@/services/api";
import { EmptyState } from "@/components/shared/EmptyState";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { DataTable, type Columna } from "@/components/admin/DataTable";
import { StatusBadge } from "@/components/shared/StatusBadge";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { AlertDialog, AlertDialogAction, AlertDialogCancel, AlertDialogContent, AlertDialogDescription, AlertDialogFooter, AlertDialogHeader, AlertDialogTitle, AlertDialogTrigger } from "@/components/ui/alert-dialog";
import { useAuth } from "@/context/auth-context";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Label } from "@/components/ui/label";
import type { UsuarioResponse } from "@/lib/types";

/** Administrators are only created on the server (deploy/crear-admin.sh): the panel does not offer the role. */
const esAdmin = (rol?: string) => rol?.trim().toUpperCase() === "ADMINISTRADOR";
const roleLabels: Record<string, string> = { CLIENTE: "Cliente", CAJERO: "Cajero", ADMINISTRADOR: "Administrador" };
/** The API sends the user role as ADMINISTRADOR but the role list as "Administrador": compare ignoring case. */
const sameRole = (a: string, b: string) => a.toLowerCase() === b.toLowerCase();

export default function AdminUsuariosPage() {
  const qc = useQueryClient();
  const { user, isReady, isAuthenticated } = useAuth();
  const [roleFilter, setRoleFilter] = useState("todos");
  const [dialogOpen, setDialogOpen] = useState(false);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [form, setForm] = useState({ email: "", password: "", idRol: "" });
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const { data: usuarios = [], isLoading, error } = useQuery({ queryKey: ["admin-usuarios"], queryFn: api.admin.usuarios.listar, enabled: isReady && isAuthenticated });
  const { data: roles = [] } = useQuery({ queryKey: ["admin-roles"], queryFn: api.admin.usuarios.roles, enabled: isReady && isAuthenticated });

  const roleMutation = useMutation({
    mutationFn: ({ id, idRol }: { id: number; idRol: number }) => api.admin.usuarios.actualizarRol(id, idRol),
    onSuccess: () => { qc.invalidateQueries({ queryKey: ["admin-usuarios"] }); toast.success("Rol actualizado"); },
    onError: (err) => toast.error(err instanceof Error ? err.message : "No se pudo actualizar el rol"),
  });
  const activeMutation = useMutation({
    mutationFn: api.admin.usuarios.toggleActivo,
    onMutate: async (id: number) => {
      await qc.cancelQueries({ queryKey: ["admin-usuarios"] });
      const previous = qc.getQueryData<UsuarioResponse[]>(["admin-usuarios"]);
      qc.setQueryData<UsuarioResponse[]>(["admin-usuarios"], (list) => list?.map((u) => (u.idUsuario === id ? { ...u, activo: !u.activo } : u)));
      return { previous };
    },
    onError: (err, _id, ctx) => {
      if (ctx?.previous) qc.setQueryData(["admin-usuarios"], ctx.previous);
      toast.error(err instanceof Error ? err.message : "No se pudo actualizar el estado");
    },
    onSuccess: () => toast.success("Estado del usuario actualizado"),
    onSettled: () => qc.invalidateQueries({ queryKey: ["admin-usuarios"] }),
  });
  const saveMutation = useMutation({
    mutationFn: () => {
      const payload = { email: form.email.trim(), ...(form.password ? { password: form.password } : {}), idRol: Number(form.idRol) };
      return editingId === null ? api.admin.usuarios.crear(payload) : api.admin.usuarios.actualizar(editingId, payload);
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["admin-usuarios"] });
      setDialogOpen(false);
      toast.success(editingId === null ? "Usuario creado" : "Usuario actualizado");
    },
    onError: (err) => {
      setFieldErrors(err instanceof ApiError ? err.fieldErrors : {});
      toast.error(err instanceof Error ? err.message : "No se pudo guardar el usuario");
    },
  });

  const openNew = () => {
    setEditingId(null);
    setFieldErrors({});
    setForm({ email: "", password: "", idRol: String(roles.find((r) => sameRole(r.nombreRol, "Cajero"))?.idRol ?? "") });
    setDialogOpen(true);
  };
  const openEdit = (usuario: typeof usuarios[number]) => {
    const role = roles.find((item) => sameRole(item.nombreRol, usuario.rol));
    setEditingId(usuario.idUsuario);
    setFieldErrors({});
    setForm({ email: usuario.email, password: "", idRol: role ? String(role.idRol) : "" });
    setDialogOpen(true);
  };

  const filtered = useMemo(
    () => usuarios.filter((u) => roleFilter === "todos" || sameRole(u.rol, roleFilter)),
    [usuarios, roleFilter],
  );

  const columnas: Columna<UsuarioResponse>[] = [
    { id: "email", header: "Email", cell: (u) => <span className="font-medium">{u.email}</span>, orden: (u) => u.email.toLowerCase() },
    {
      id: "rol", header: "Rol", orden: (u) => u.rol,
      cell: (u) => (
        <Select
          value={roles.find((r) => sameRole(r.nombreRol, u.rol))?.nombreRol ?? ""}
          onValueChange={(value) => { const role = roles.find((r) => r.nombreRol === value); if (role) roleMutation.mutate({ id: u.idUsuario, idRol: role.idRol }); }}
          disabled={roleMutation.isPending || u.idUsuario === user?.idUsuario}
        >
          <SelectTrigger className="h-8 w-44" aria-label={`Rol de ${u.email}`}><SelectValue /></SelectTrigger>
          <SelectContent>{roles.filter((role) => !esAdmin(role.nombreRol) || esAdmin(u.rol)).map((role) => <SelectItem key={role.idRol} value={role.nombreRol}>{roleLabels[role.nombreRol.toUpperCase()] ?? role.nombreRol}</SelectItem>)}</SelectContent>
        </Select>
      ),
    },
    { id: "estado", header: "Estado", orden: (u) => Number(u.activo), cell: (u) => <StatusBadge tono={u.activo ? "ok" : "neutro"}>{u.activo ? "Activo" : "Desactivado"}</StatusBadge> },
    { id: "telefono", header: "Teléfono", cell: (u) => <span className="text-muted-foreground">{u.telefono ?? "—"}</span>, ocultarDebajo: "md" },
    {
      id: "acciones", header: <span className="sr-only">Acciones</span>, align: "right",
      cell: (u) => (
        <div className="flex items-center justify-end gap-2">
          <Button variant="outline" size="sm" onClick={() => openEdit(u)}><Pencil className="size-3.5" /> Editar</Button>
          <AlertDialog>
            <AlertDialogTrigger asChild>
              <Button variant="outline" size="sm" disabled={u.idUsuario === user?.idUsuario || activeMutation.isPending}>{u.activo ? "Desactivar" : "Activar"}</Button>
            </AlertDialogTrigger>
            <AlertDialogContent>
              <AlertDialogHeader>
                <AlertDialogTitle>{u.activo ? "Desactivar usuario" : "Activar usuario"}</AlertDialogTitle>
                <AlertDialogDescription>{u.activo ? `¿Desactivar a ${u.email}? No podrá iniciar sesión.` : `¿Activar a ${u.email}?`}</AlertDialogDescription>
              </AlertDialogHeader>
              <AlertDialogFooter>
                <AlertDialogCancel>Cancelar</AlertDialogCancel>
                <AlertDialogAction onClick={() => activeMutation.mutate(u.idUsuario)}>{u.activo ? "Desactivar" : "Activar"}</AlertDialogAction>
              </AlertDialogFooter>
            </AlertDialogContent>
          </AlertDialog>
        </div>
      ),
    },
  ];

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-4"><div><h2 className="text-title">Usuarios</h2><p className="text-sm text-muted-foreground">Administrá roles, acceso y contraseñas temporales.</p></div><Button onClick={openNew}><Plus className="size-4" /> Nuevo usuario</Button></div>
      {error ? (
        <EmptyState icon={AlertCircle} title="Error al cargar usuarios" description={error.message} />
      ) : (
        <DataTable
          columnas={columnas}
          datos={filtered}
          idFila={(u) => u.idUsuario}
          cargando={isLoading}
          textoBusqueda={(u) => `${u.email} ${u.telefono ?? ""}`}
          placeholderBusqueda="Buscar por email o teléfono…"
          ordenInicial={{ columna: "email", asc: true }}
          porPagina={25}
          barra={
            <Select value={roleFilter} onValueChange={setRoleFilter}>
              <SelectTrigger className="w-48" aria-label="Filtrar por rol"><SelectValue /></SelectTrigger>
              <SelectContent><SelectItem value="todos">Todos los roles</SelectItem>{roles.map((role) => <SelectItem key={role.idRol} value={role.nombreRol}>{roleLabels[role.nombreRol.toUpperCase()] ?? role.nombreRol}</SelectItem>)}</SelectContent>
            </Select>
          }
          vacio={<EmptyState icon={Users} title="Sin usuarios" description="No hay usuarios que coincidan con el filtro." />}
        />
      )}
      <p className="flex items-center gap-2 text-xs text-muted-foreground"><ShieldCheck className="size-4" /> Por seguridad, no podés modificar tu propio rol ni desactivar tu cuenta.</p>
       <Dialog open={dialogOpen} onOpenChange={setDialogOpen}><DialogContent><DialogHeader><DialogTitle>{editingId === null ? "Nuevo usuario" : "Editar usuario"}</DialogTitle><DialogDescription>La contraseña se envía al servidor y nunca se muestra en texto plano después de guardar.</DialogDescription></DialogHeader><div className="space-y-4"><div className="space-y-2"><Label htmlFor="usuario-email">Email</Label><Input id="usuario-email" type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} required aria-invalid={!!fieldErrors.email} />{fieldErrors.email && <p className="text-xs text-destructive">{fieldErrors.email}</p>}</div><div className="space-y-2"><Label htmlFor="usuario-password">Contraseña temporal</Label><Input id="usuario-password" type="password" value={form.password} onChange={(e) => setForm({ ...form, password: e.target.value })} placeholder={editingId === null ? "Mínimo 8 caracteres, letras y números" : "Dejar vacío para conservarla"} required={editingId === null} aria-invalid={!!fieldErrors.password} />{fieldErrors.password && <p className="text-xs text-destructive">{fieldErrors.password}</p>}</div><div className="space-y-2"><Label>Rol</Label><Select value={form.idRol} onValueChange={(idRol) => setForm({ ...form, idRol })}><SelectTrigger aria-invalid={!!fieldErrors.idRol}><SelectValue placeholder="Seleccionar rol" /></SelectTrigger><SelectContent>{roles.filter((role) => !esAdmin(role.nombreRol) || esAdmin(usuarios.find((u) => u.idUsuario === editingId)?.rol)).map((role) => <SelectItem key={role.idRol} value={String(role.idRol)}>{roleLabels[role.nombreRol] ?? role.nombreRol}</SelectItem>)}</SelectContent></Select>{fieldErrors.idRol && <p className="text-xs text-destructive">{fieldErrors.idRol}</p>}</div></div><DialogFooter><Button onClick={() => saveMutation.mutate()} disabled={saveMutation.isPending || !form.email || (editingId === null && !form.password) || !form.idRol} >{saveMutation.isPending ? "Guardando..." : "Guardar usuario"}</Button></DialogFooter></DialogContent></Dialog>
    </div>
  );
}
