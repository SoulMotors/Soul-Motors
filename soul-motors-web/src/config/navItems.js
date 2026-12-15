import {
  ClipboardList,
  DollarSign,
  Package,
  Users,
  UserPlus,
  KeyRound,
  LayoutDashboard
} from 'lucide-vue-next'

/**
 * Menú lateral centralizado por rol (BUG-13).
 *
 * Antes cada vista definía su propio arreglo de navItems con keys/labels/iconos
 * distintos, por lo que "Clientes" y "Credenciales" (solo administrador)
 * desaparecían al navegar a Órdenes/Inventario/Auditoría/etc. y los iconos eran
 * inconsistentes entre vistas. Esta función es la única fuente de verdad.
 *
 * Notas de ruteo:
 * - key 'finanzas' se resuelve por rol (redirect /finanzas o routesMap de cada
 *   vista): administrador -> /admin?seccion=finanzas, gerente -> /gerente. El
 *   label cambia a "Gerencia" para gerente.
 * - keys 'clientes'/'credenciales' solo se muestran al administrador y se
 *   enrutan a /admin?seccion=<key> (ver App.changeView y routesMap de DashboardBI).
 *
 * @param {string} rol Rol normalizado ('ADMINISTRADOR' | 'GERENTE' | ...).
 */
export function navItemsPorRol(rol) {
  const esAdmin = rol === 'ADMINISTRADOR'
  const esGerente = rol === 'GERENTE'

  const items = [
    { key: 'ordenes', label: 'Órdenes', icon: ClipboardList },
    { key: 'finanzas', label: esGerente ? 'Gerencia' : 'Finanzas', icon: DollarSign },
    { key: 'inventario', label: 'Inventario', icon: Package },
    { key: 'trabajadores', label: 'Trabajadores', icon: Users }
  ]

  if (esAdmin) {
    items.push(
      { key: 'clientes', label: 'Clientes', icon: UserPlus },
      { key: 'credenciales', label: 'Credenciales', icon: KeyRound }
    )
  }

  if (esAdmin || esGerente) {
    items.push(
      { key: 'auditoria', label: 'Auditoría', icon: LayoutDashboard },
      { key: 'dashboard-bi', label: 'Dashboard BI', icon: LayoutDashboard },
      { key: 'proveedores', label: 'Proveedores', icon: Package }
    )
  }

  return items
}
