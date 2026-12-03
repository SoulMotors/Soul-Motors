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
    etiquetaPeriodo: 'Mes en curso (Diciembre)',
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
      { etiqueta: '01-05 Dic', ingresos: 6800000, egresos: 2540000, ordenes: 13 },
      { etiqueta: '06-12 Dic', ingresos: 6400000, egresos: 2390000, ordenes: 12 },
      { etiqueta: '13-20 Dic', ingresos: 3600000, egresos: 1350000, ordenes: 7 },
      { etiqueta: '21-31 Dic', ingresos: 2400000, egresos: 900000, ordenes: 5 }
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

function normalizarRespuestaBi(raw, fallback) {
  const src = raw?.data && typeof raw.data === 'object' ? raw.data : raw;
  const kpisRaw = src?.kpis || src || {};

  const ingresos = Number(kpisRaw.ingresos ?? kpisRaw.totalIngresos ?? fallback.kpis.ingresos);
  const egresos = Number(
    kpisRaw.egresos ?? kpisRaw.totalEgresos ?? kpisRaw.perdidas ?? fallback.kpis.egresos
  );
  const balanceNeto = Number(
    kpisRaw.balanceNeto ?? kpisRaw.balance ?? ingresos - egresos
  );

  return {
    periodo: src?.periodo || fallback.periodo,
    etiquetaPeriodo: src?.etiquetaPeriodo || fallback.etiquetaPeriodo,
    kpis: {
      ingresos,
      egresos,
      balanceNeto,
      ordenesAtendidas: Number(
        kpisRaw.ordenesAtendidas ?? kpisRaw.serviciosAtendidos ?? fallback.kpis.ordenesAtendidas
      ),
      ordenesEnProceso: Number(
        kpisRaw.ordenesEnProceso ?? kpisRaw.motosEnSeguimiento ?? fallback.kpis.ordenesEnProceso
      ),
      stockCritico: Number(kpisRaw.stockCritico ?? fallback.kpis.stockCritico),
      proveedoresIncumplidos: Number(
        kpisRaw.proveedoresIncumplidos ?? fallback.kpis.proveedoresIncumplidos
      ),
      cumplimientoEntrega: Number(
        kpisRaw.cumplimientoEntrega ?? fallback.kpis.cumplimientoEntrega
      )
    },
    series:
      Array.isArray(src?.series) && src.series.length
        ? src.series.map((s, idx) => ({
            etiqueta: s.etiqueta ?? s.label ?? s.fecha ?? `P${idx + 1}`,
            ingresos: Number(s.ingresos ?? 0),
            egresos: Number(s.egresos ?? s.perdidas ?? 0),
            ordenes: Number(s.ordenes ?? s.servicios ?? 0)
          }))
        : fallback.series,
    distribucionIngresos:
      Array.isArray(src?.distribucionIngresos) && src.distribucionIngresos.length
        ? src.distribucionIngresos
        : fallback.distribucionIngresos,
    alertasOperativas:
      Array.isArray(src?.alertasOperativas) && src.alertasOperativas.length
        ? src.alertasOperativas
        : fallback.alertasOperativas
  };
}

export async function obtenerResumenDashboardBi(periodo = '7d') {
  const clave = ['7d', '30d', 'mes'].includes(periodo) ? periodo : '7d';
  const localData = leerRespaldoLocal();
  const fallback = localData[clave] || DATASETS_RESPALDO['7d'];

  const endpointsCandidatos = ['/dashboard/bi', '/bi/resumen', '/dashboard'];

  for (const ruta of endpointsCandidatos) {
    try {
      const { data } = await api.get(ruta, { params: { periodo: clave } });
      if (data && typeof data === 'object') {
        return {
          datos: normalizarRespuestaBi(data, fallback),
          desdeApi: true
        };
      }
    } catch {
      // Continuar con el siguiente endpoint o respaldo local
    }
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