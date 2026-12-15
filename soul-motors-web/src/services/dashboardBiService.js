import api from './api';

const STORAGE_KEY = 'sm_s3_t08_dashboard_bi_fallback';

const DATASETS_RESPALDO = {
  '7d': {
    periodo: '7d',
    etiquetaPeriodo: 'Últimos 7 días',
    kpis: {
      ingresos: 14850000,
      egresos: 5420000,
      balanceNeto: 9430000,
      ordenesAtendidas: 28,
      ordenesEnProceso: 6,
      stockCritico: 4,
      proveedoresIncumplidos: 1,
      cumplimientoEntrega: 92.5
    },
    series: [
      { etiqueta: 'Lun', ingresos: 1950000, egresos: 720000, ordenes: 4 },
      { etiqueta: 'Mar', ingresos: 2100000, egresos: 810000, ordenes: 4 },
      { etiqueta: 'Mié', ingresos: 1850000, egresos: 640000, ordenes: 3 },
      { etiqueta: 'Jue', ingresos: 2450000, egresos: 950000, ordenes: 5 },
      { etiqueta: 'Vie', ingresos: 2600000, egresos: 880000, ordenes: 5 },
      { etiqueta: 'Sáb', ingresos: 2300000, egresos: 890000, ordenes: 4 },
      { etiqueta: 'Dom', ingresos: 1500000, egresos: 500000, ordenes: 3 }
    ],
    distribucionIngresos: [
      { categoria: 'Servicios de taller y mano de obra', monto: 8450000, porcentaje: 57 },
      { categoria: 'Venta de repuestos y mostrador', monto: 4620000, porcentaje: 31 },
      { categoria: 'Garantías y revisiones técnicas', monto: 1780000, porcentaje: 12 }
    ],
    alertasOperativas: [
      {
        id: 'BI-1',
        tipo: 'warn',
        titulo: '1 pedido a proveedor en estado INCUMPLIDO',
        detalle: 'Revisar reasignación por prioridad, costo o tiempo de entrega en /proveedores.'
      },
      {
        id: 'BI-2',
        tipo: 'info',
        titulo: '4 referencias con stock ajustado',
        detalle: 'Verificar reposición preventiva en inventario y compras.'
      },
      {
        id: 'BI-3',
        tipo: 'ok',
        titulo: '92.5% de cumplimiento en tiempos estimados',
        detalle: 'Ritmo estable de atención en órdenes y mostrador.'
      }
    ]
  },
  '30d': {
    periodo: '30d',
    etiquetaPeriodo: 'Últimos 30 días',
    kpis: {
      ingresos: 58400000,
      egresos: 22150000,
      balanceNeto: 36250000,
      ordenesAtendidas: 114,
      ordenesEnProceso: 9,
      stockCritico: 5,
      proveedoresIncumplidos: 2,
      cumplimientoEntrega: 90.8
    },
    series: [
      { etiqueta: 'Sem 1', ingresos: 13200000, egresos: 5100000, ordenes: 26 },
      { etiqueta: 'Sem 2', ingresos: 14600000, egresos: 5650000, ordenes: 29 },
      { etiqueta: 'Sem 3', ingresos: 15100000, egresos: 5400000, ordenes: 30 },
      { etiqueta: 'Sem 4', ingresos: 15500000, egresos: 6000000, ordenes: 29 }
    ],
    distribucionIngresos: [
      { categoria: 'Servicios de taller y mano de obra', monto: 33300000, porcentaje: 57 },
      { categoria: 'Venta de repuestos y mostrador', monto: 18100000, porcentaje: 31 },
      { categoria: 'Garantías y revisiones técnicas', monto: 7000000, porcentaje: 12 }
    ],
    alertasOperativas: [
      {
        id: 'BI-10',
        tipo: 'warn',
        titulo: '2 pedidos a proveedor con incidencia registrada',
        detalle: 'Monitorear tiempos de proveedores alternativos en reasignaciones.'
      },
      {
        id: 'BI-11',
        tipo: 'info',
        titulo: 'Margen operativo neto del 62%',
        detalle: 'Balance favorable entre ingresos de servicios/mostrador y egresos.'
      }
    ]
  },
  mes: {
    periodo: 'mes',
    etiquetaPeriodo: 'Mes en curso',
    kpis: {
      ingresos: 19200000,
      egresos: 7180000,
      balanceNeto: 12020000,
      ordenesAtendidas: 37,
      ordenesEnProceso: 6,
      stockCritico: 4,
      proveedoresIncumplidos: 1,
      cumplimientoEntrega: 93.1
    },
    series: [
      { etiqueta: '01-05', ingresos: 6800000, egresos: 2540000, ordenes: 13 },
      { etiqueta: '06-12', ingresos: 6400000, egresos: 2390000, ordenes: 12 },
      { etiqueta: '13-20', ingresos: 3600000, egresos: 1350000, ordenes: 7 },
      { etiqueta: '21-31', ingresos: 2400000, egresos: 900000, ordenes: 5 }
    ],
    distribucionIngresos: [
      { categoria: 'Servicios de taller y mano de obra', monto: 10944000, porcentaje: 57 },
      { categoria: 'Venta de repuestos y mostrador', monto: 5952000, porcentaje: 31 },
      { categoria: 'Garantías y revisiones técnicas', monto: 2304000, porcentaje: 12 }
    ],
    alertasOperativas: [
      {
        id: 'BI-20',
        tipo: 'ok',
        titulo: 'Inicio de mes con balance positivo',
        detalle: 'Ingresos superan egresos operativos en el periodo actual.'
      }
    ]
  }
};

function clonar(data) {
  return JSON.parse(JSON.stringify(data));
}

function leerRespaldoLocal() {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) {
      const base = clonar(DATASETS_RESPALDO);
      localStorage.setItem(STORAGE_KEY, JSON.stringify(base));
      return base;
    }
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === 'object' ? parsed : clonar(DATASETS_RESPALDO);
  } catch {
    return clonar(DATASETS_RESPALDO);
  }
}

function formatoFechaIso(date) {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

function construirParametrosBi(clave) {
  const hoy = new Date();
  const hasta = formatoFechaIso(hoy);
  const desdeDate = new Date(hoy);

  if (clave === '7d') {
    desdeDate.setDate(hoy.getDate() - 7);
    return {
      granularidad: 'SEMANA',
      desde: formatoFechaIso(desdeDate),
      hasta,
      topLimit: 10
    };
  }

  if (clave === '30d') {
    desdeDate.setDate(hoy.getDate() - 30);
    return {
      granularidad: 'SEMANA',
      desde: formatoFechaIso(desdeDate),
      hasta,
      topLimit: 10
    };
  }

  const inicioMes = new Date(hoy.getFullYear(), hoy.getMonth(), 1);
  return {
    granularidad: 'MES',
    desde: formatoFechaIso(inicioMes),
    hasta,
    topLimit: 10
  };
}

function formatearEtiquetaPeriodo(periodoValor, idx) {
  if (!periodoValor) return `P${idx + 1}`;
  const str = String(periodoValor);
  if (/^\d{4}-\d{2}-\d{2}$/.test(str)) {
    const [, mes, dia] = str.split('-');
    return `${dia}/${mes}`;
  }
  return str;
}

function normalizarResumenBackend(raw, clave, fallback) {
  const src = raw?.data && typeof raw.data === 'object' ? raw.data : raw;
  const pnlList = Array.isArray(src?.ingresosPnl) ? src.ingresosPnl : [];
  const alertasStock = Array.isArray(src?.alertasStock) ? src.alertasStock : [];
  const cumplimientoList = Array.isArray(src?.cumplimientoProveedores)
    ? src.cumplimientoProveedores
    : [];
  const conteosList = Array.isArray(src?.conteoEstados) ? src.conteoEstados : [];

  const tieneDatosReales =
    pnlList.length > 0 ||
    alertasStock.length > 0 ||
    cumplimientoList.length > 0 ||
    conteosList.length > 0;

  if (!tieneDatosReales) {
    return null;
  }

  const ingresos = pnlList.reduce((acc, row) => acc + Number(row?.ingresosTotales ?? 0), 0);
  const egresos = pnlList.reduce(
    (acc, row) => acc + Number(row?.egresosComprasProveedor ?? 0),
    0
  );
  const margenNetoPnl = pnlList.reduce(
    (acc, row) => acc + Number(row?.margenOperativoNeto ?? 0),
    0
  );
  const balanceNeto = pnlList.some((r) => r?.margenOperativoNeto != null)
    ? margenNetoPnl
    : ingresos - egresos;

  // Órdenes atendidas = solo órdenes de taller pagadas (no suma ventas de mostrador).
  const ordenesAtendidas = pnlList.reduce(
    (acc, row) => acc + Number(row?.cantidadOrdenesPagadas ?? 0),
    0
  );

  const ordenesEnProceso = conteosList
    .filter((c) => {
      const estado = String(c?.estado || '').toUpperCase();
      return estado.includes('PROCESO') || estado.includes('PENDIENTE') || estado.includes('ABIERT');
    })
    .reduce((acc, c) => acc + Number(c?.cantidad ?? 0), 0);

  const stockCritico = alertasStock.filter(
    (a) => Number(a?.unidadesFaltantes ?? 0) > 0 || Number(a?.stockActual ?? 0) <= Number(a?.stockMinimo ?? 0)
  ).length;

  const proveedoresIncumplidos = cumplimientoList.reduce(
    (acc, p) => acc + Number(p?.pedidosIncumplidosOReasignados ?? 0),
    0
  );

  // Sin fallback simulado: si el backend no trae cumplimiento real, queda null y la vista
  // muestra «—».
  const cumplimientoEntrega = cumplimientoList.length
    ? Number(
        (
          cumplimientoList.reduce(
            (acc, p) => acc + Number(p?.tasaCumplimientoPorcentaje ?? 0),
            0
          ) / cumplimientoList.length
        ).toFixed(1)
      )
    : null;

  const series = pnlList.map((row, idx) => ({
    etiqueta: formatearEtiquetaPeriodo(row?.periodo, idx),
    ingresos: Number(row?.ingresosTotales ?? 0),
    egresos: Number(row?.egresosComprasProveedor ?? 0),
    ordenes:
      Number(row?.cantidadOrdenesPagadas ?? 0) + Number(row?.cantidadVentasMostrador ?? 0)
  }));

  const ingTaller = pnlList.reduce((acc, r) => acc + Number(r?.ingresosTaller ?? 0), 0);
  const ingMostrador = pnlList.reduce((acc, r) => acc + Number(r?.ingresosMostrador ?? 0), 0);
  const totalDist = ingTaller + ingMostrador;

  const distribucionIngresos =
    totalDist > 0
      ? [
          {
            categoria: 'Servicios de taller',
            monto: ingTaller,
            porcentaje: Math.round((ingTaller / totalDist) * 100)
          },
          {
            categoria: 'Venta de repuestos y mostrador',
            monto: ingMostrador,
            porcentaje: Math.max(0, 100 - Math.round((ingTaller / totalDist) * 100))
          }
        ]
      : fallback.distribucionIngresos;

  const alertasOperativas = [];
  if (proveedoresIncumplidos > 0) {
    alertasOperativas.push({
      id: 'BI-PROV',
      tipo: 'warn',
      titulo: `${proveedoresIncumplidos} pedido(s) con incidencia o reasignación`,
      detalle: 'Revisar cumplimiento de proveedores en /proveedores.'
    });
  }
  if (stockCritico > 0) {
    alertasOperativas.push({
      id: 'BI-STOCK',
      tipo: 'info',
      titulo: `${stockCritico} pieza(s) en alerta de stock`,
      detalle: 'Verificar reposición en inventario y órdenes.'
    });
  }
  if (!alertasOperativas.length) {
    alertasOperativas.push(...fallback.alertasOperativas);
  }

  return {
    periodo: clave,
    etiquetaPeriodo: fallback.etiquetaPeriodo,
    kpis: {
      ingresos,
      egresos,
      balanceNeto,
      ordenesAtendidas,
      ordenesEnProceso,
      stockCritico,
      proveedoresIncumplidos,
      cumplimientoEntrega
    },
    series: series.length ? series : fallback.series,
    distribucionIngresos,
    alertasOperativas
  };
}

export async function obtenerResumenDashboardBi(periodo = '7d') {
  const clave = ['7d', '30d', 'mes'].includes(periodo) ? periodo : '7d';
  const localData = leerRespaldoLocal();
  const fallback = localData[clave] || DATASETS_RESPALDO['7d'];

  try {
    const params = construirParametrosBi(clave);
    const { data } = await api.get('/bi/resumen', { params });
    const normalizado = normalizarResumenBackend(data, clave, fallback);
    if (normalizado) {
      return {
        datos: normalizado,
        desdeApi: true
      };
    }
  } catch {
    // Usar respaldo local si el backend no está disponible o responde error
  }

  return {
    datos: clonar(fallback),
    desdeApi: false
  };
}

export function restablecerRespaldoBi() {
  const base = clonar(DATASETS_RESPALDO);
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(base));
  } catch {
    // Ignorar en entornos restringidos
  }
  return base;
}
