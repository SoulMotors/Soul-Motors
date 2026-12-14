<template>
  <section class="card inv-card">
    <div class="inv-header">
      <div class="inv-left">
        <MetricsMenu :items="menuItems">
          <template #total>
            <div class="mm-stats">
              <div class="mm-stat"><span>Referencias</span><strong>{{ products.length }}</strong></div>
              <div class="mm-stat"><span>Unidades en bodega</span><strong class="mm-orange">{{ totalUnits }}</strong></div>
            </div>
            <div class="mm-toolbar">
              <div class="mm-field">
                <label>Ordenar por</label>
                <select v-model="ctl.total.sort" class="mm-select">
                  <option v-for="o in sortOptions" :key="o.value" :value="o.value">{{ o.label }}</option>
                </select>
              </div>
              <div class="mm-field">
                <label>Categoría</label>
                <select v-model="ctl.total.cat" class="mm-select">
                  <option value="">Todas las categorías</option>
                  <option v-for="c in categories" :key="c" :value="c">{{ c }}</option>
                </select>
              </div>
              <div class="mm-seg">
                <button :class="{ active: ctl.total.view === 'list' }" @click="ctl.total.view = 'list'"><List :size="14" /> Lista</button>
                <button :class="{ active: ctl.total.view === 'cards' }" @click="ctl.total.view = 'cards'"><LayoutGrid :size="14" /> Tarjetas</button>
              </div>
            </div>
            <ProductCollection :items="panelList('total')" :view="ctl.total.view" compact @open="selected = $event" />
            <p v-if="!panelList('total').length" class="mm-empty">No hay repuestos en esa categoría.</p>
          </template>

          <template #critico>
            <div class="mm-stats">
              <div class="mm-stat"><span>Ítems urgentes</span><strong class="mm-red">{{ criticalCount }}</strong></div>
              <div class="mm-stat"><span>Stock medio</span><strong class="mm-yellow">{{ mediumCount }}</strong></div>
            </div>
            <div class="mm-toolbar">
              <div class="mm-field">
                <label>Ordenar por</label>
                <select v-model="ctl.critico.sort" class="mm-select">
                  <option v-for="o in sortOptions" :key="o.value" :value="o.value">{{ o.label }}</option>
                </select>
              </div>
              <div class="mm-field">
                <label>Categoría</label>
                <select v-model="ctl.critico.cat" class="mm-select">
                  <option value="">Todas las categorías</option>
                  <option v-for="c in categories" :key="c" :value="c">{{ c }}</option>
                </select>
              </div>
              <div class="mm-seg">
                <button :class="{ active: ctl.critico.view === 'list' }" @click="ctl.critico.view = 'list'"><List :size="14" /> Lista</button>
                <button :class="{ active: ctl.critico.view === 'cards' }" @click="ctl.critico.view = 'cards'"><LayoutGrid :size="14" /> Tarjetas</button>
              </div>
            </div>
            <ProductCollection :items="panelList('critico')" :view="ctl.critico.view" compact @open="selected = $event" />
            <p v-if="!panelList('critico').length" class="mm-empty">No hay repuestos en stock crítico con ese filtro.</p>
          </template>

          <template #valor>
            <div class="mm-stats">
              <div class="mm-stat"><span>Valor total</span><strong class="mm-green">$ {{ formatCOP(inventoryValue) }}</strong></div>
              <div class="mm-stat"><span>Unidades</span><strong>{{ totalUnits }}</strong></div>
            </div>
            <h4 class="mm-section-title">Valor por categoría</h4>
            <div class="mm-list">
              <div v-for="c in valueByCategory" :key="c.name" class="mm-row">
                <div class="mm-row-main">
                  <strong>{{ c.name }}</strong>
                  <div class="mm-bar"><i :style="{ width: c.pct + '%', background: '#2ECC71' }"></i></div>
                </div>
                <div class="mm-row-end">$ {{ formatCOP(c.value) }}<small>{{ c.pct }}%</small></div>
              </div>
            </div>
            <h4 class="mm-section-title">Productos de mayor valor en bodega</h4>
            <div class="mm-list">
              <button v-for="p in topByValue" :key="p.id ?? p.code" class="mm-row" @click="selected = p">
                <div class="mm-row-main"><strong>{{ p.name }}</strong><small>{{ p.stock }} u. × $ {{ formatCOP(p.price) }}</small></div>
                <div class="mm-row-end">$ {{ formatCOP(p.price * p.stock) }}</div>
              </button>
            </div>
          </template>
        </MetricsMenu>

        <div class="header-titles">
          <h3>Catálogo Global de Inventario</h3>
          <p>Ordenado automáticamente de menor a mayor stock disponible</p>
        </div>
      </div>

      <div class="inv-controls">
        <div class="search-box">
          <Search :size="16" class="search-ico" />
          <input v-model="searchQuery" type="text" placeholder="Buscar repuesto..." class="search-input" />
        </div>
        <div class="view-toggle">
          <button :class="['toggle-btn', { active: viewMode === 'list' }]" @click="viewMode = 'list'"><List :size="15" /><span>Lista</span></button>
          <button :class="['toggle-btn', { active: viewMode === 'cards' }]" @click="viewMode = 'cards'"><LayoutGrid :size="15" /><span>Tarjetas</span></button>
        </div>
        <button v-if="puedeEditar" type="button" class="inv-nueva-btn" @click="abrirCrearPieza"><Plus :size="15" /><span>Nueva pieza</span></button>
      </div>
    </div>

    <p v-if="!sortedProducts.length" class="empty">No hay repuestos que coincidan con la búsqueda.</p>
    <ProductCollection :items="sortedProducts" :view="viewMode" @open="selected = $event" />

    <div v-if="puedeEditar" class="inv-admin">
      <h4 class="inv-admin-title">Gestión de inventario (Administrador)</h4>
      <div class="inv-admin-table">
        <div class="inv-admin-row inv-admin-head">
          <span>Código</span><span>Nombre</span><span>Categoría</span><span>Stock</span><span>Mín</span><span>Precio</span><span>Acciones</span>
        </div>
        <div v-for="p in sortedProducts" :key="p.id ?? p.code" class="inv-admin-row">
          <span>{{ p.code }}</span>
          <span>{{ p.name }}</span>
          <span>{{ p.category }}</span>
          <span>{{ p.stock }}</span>
          <span>{{ p.stockMinimo ?? '—' }}</span>
          <span>$ {{ formatCOP(p.price) }}</span>
          <span class="inv-admin-actions">
            <template v-if="idRealPieza(p)">
              <button type="button" @click="abrirEditarPieza(p)"><Pencil :size="13" /> Editar</button>
              <button type="button" @click="abrirEntrada(p)"><PackagePlus :size="13" /> Stock</button>
            </template>
            <span v-else class="inv-sin-id" title="El servidor no devolvió un identificador válido para esta pieza; no puede gestionarse.">
              <AlertTriangle :size="12" /> Sin id del servidor
            </span>
          </span>
        </div>
      </div>
    </div>

    <ProductDetailModal v-if="selected" :product="selected" @close="selected = null" />

    <BigModal v-if="showPiezaModal" :title="piezaEditando ? 'Editar pieza' : 'Nueva pieza'" @close="showPiezaModal = false">
      <div class="inv-form">
        <label>Código *</label>
        <input v-model="piezaForm.codigo" class="inv-input" :disabled="!!piezaEditando" />
        <label>Nombre *</label>
        <input v-model="piezaForm.nombre" class="inv-input" maxlength="80" />
        <label>Categoría</label>
        <input v-model="piezaForm.categoria" class="inv-input" maxlength="40" />
        <template v-if="!piezaEditando">
          <label>Stock inicial</label>
          <input v-model.number="piezaForm.stock" type="number" min="0" class="inv-input" />
        </template>
        <p v-else class="inv-hint">El stock actual ({{ piezaEditando.stock }}) se ajusta con entradas, no desde la edición.</p>
        <label>Stock mínimo</label>
        <input v-model.number="piezaForm.stockMinimo" type="number" min="0" class="inv-input" />
        <label>Precio</label>
        <input v-model.number="piezaForm.precio" type="number" min="0" class="inv-input" />
        <p v-if="errorInv" class="inv-error" role="alert">{{ errorInv }}</p>
      </div>
      <template #footer>
        <button type="button" class="inv-btn ghost" :disabled="guardandoInv" @click="showPiezaModal = false">Cancelar</button>
        <button type="button" class="inv-btn primary" :disabled="guardandoInv" @click="guardarPieza">{{ guardandoInv ? 'Guardando…' : 'Guardar' }}</button>
      </template>
    </BigModal>

    <BigModal
      v-if="showEntradaModal"
      title="Entrada de stock"
      :subtitle="entradaPieza ? (entradaPieza.name + ' · stock actual ' + entradaPieza.stock) : ''"
      @close="showEntradaModal = false"
    >
      <div class="inv-form">
        <label>Cantidad a ingresar *</label>
        <input v-model.number="entradaForm.cantidad" type="number" min="1" class="inv-input" />
        <label>Motivo (opcional)</label>
        <input v-model="entradaForm.motivo" class="inv-input" maxlength="120" />
        <p v-if="errorInv" class="inv-error" role="alert">{{ errorInv }}</p>
      </div>
      <template #footer>
        <button type="button" class="inv-btn ghost" :disabled="guardandoInv" @click="showEntradaModal = false">Cancelar</button>
        <button type="button" class="inv-btn primary" :disabled="guardandoInv" @click="guardarEntrada">{{ guardandoInv ? 'Registrando…' : 'Registrar entrada' }}</button>
      </template>
    </BigModal>
  </section>
</template>

<script setup>
import { ref, reactive, computed } from 'vue'
import { Package, AlertTriangle, DollarSign, Search, List, LayoutGrid, Plus, Pencil, PackagePlus } from 'lucide-vue-next'
import MetricsMenu from './MetricsMenu.vue'
import ProductCollection from './ProductCollection.vue'
import ProductDetailModal from './ProductDetailModal.vue'
import BigModal from './BigModal.vue'
import { formatCOP } from '../data/productos'
import { crearPiezaInventario, actualizarPiezaInventario, registrarEntradaStock } from '../services/inventarioService'
import { extraerMensajeError } from '../utils/apiError'

const props = defineProps({
  products: { type: Array, default: () => [] },
  puedeEditar: { type: Boolean, default: false }
})
const emit = defineEmits(['changed'])

const searchQuery = ref('')
const viewMode = ref('list')
const selected = ref(null)

// BUG-12: gestión de inventario (solo Administrador). El stock actual NO se edita de forma
// directa: se incrementa mediante entradas (POST /piezas/{id}/entradas).
const defaultPiezaForm = () => ({ codigo: '', nombre: '', categoria: 'GENERAL', stock: 0, stockMinimo: 3, precio: 0 })
// Editar/Entrada necesitan el id real del backend. normalizarProductoInventario cae a un id
// sintetico ('pieza-N') cuando la respuesta no trae id; en ese caso no hay ruta valida.
// Las rutas de escritura (PUT /piezas/{id}, POST /piezas/{id}/entradas) requieren un id
// real del backend: numérico, entero y positivo. El id sintético 'pieza-N' de
// normalizarProductoInventario (respuesta sin id) no es válido para construir rutas.
const idRealPieza = (p) => {
  const n = Number(p?.id)
  return Number.isInteger(n) && n > 0
}
const showPiezaModal = ref(false)
const piezaEditando = ref(null)
const piezaForm = reactive(defaultPiezaForm())
const showEntradaModal = ref(false)
const entradaPieza = ref(null)
const entradaForm = reactive({ cantidad: null, motivo: '' })
const guardandoInv = ref(false)
const errorInv = ref('')

const abrirCrearPieza = () => {
  piezaEditando.value = null
  Object.assign(piezaForm, defaultPiezaForm())
  errorInv.value = ''
  showPiezaModal.value = true
}
const abrirEditarPieza = (p) => {
  if (!idRealPieza(p)) return
  piezaEditando.value = p
  Object.assign(piezaForm, {
    codigo: p.code || p.codigo || '',
    nombre: p.name || p.nombre || '',
    categoria: p.category || p.categoria || 'GENERAL',
    stock: Number(p.stock) || 0,
    stockMinimo: Number(p.stockMinimo ?? 3) || 0,
    precio: Number(p.price ?? p.precio ?? 0) || 0
  })
  errorInv.value = ''
  showPiezaModal.value = true
}
const guardarPieza = async () => {
  if (guardandoInv.value) return
  if (!piezaForm.codigo.trim() || !piezaForm.nombre.trim()) {
    errorInv.value = 'Código y nombre son obligatorios.'
    return
  }
  // Validación de id también aquí, independiente de que el botón esté deshabilitado.
  if (piezaEditando.value && !idRealPieza(piezaEditando.value)) {
    errorInv.value = 'La pieza no tiene un identificador válido del servidor; no se puede editar.'
    return
  }
  guardandoInv.value = true
  errorInv.value = ''
  try {
    if (piezaEditando.value) {
      // En edición NO se modifica el stock: se conserva el actual de la pieza.
      await actualizarPiezaInventario(piezaEditando.value.id, {
        codigo: piezaForm.codigo,
        nombre: piezaForm.nombre,
        categoria: piezaForm.categoria,
        stock: Number(piezaEditando.value.stock) || 0,
        stockMinimo: piezaForm.stockMinimo,
        precio: piezaForm.precio
      })
    } else {
      await crearPiezaInventario({
        codigo: piezaForm.codigo,
        nombre: piezaForm.nombre,
        categoria: piezaForm.categoria,
        stock: piezaForm.stock,
        stockMinimo: piezaForm.stockMinimo,
        precio: piezaForm.precio
      })
    }
    showPiezaModal.value = false
    emit('changed')
  } catch (err) {
    errorInv.value = extraerMensajeError(err, 'No se pudo guardar la pieza.')
  } finally {
    guardandoInv.value = false
  }
}
const abrirEntrada = (p) => {
  if (!idRealPieza(p)) return
  entradaPieza.value = p
  entradaForm.cantidad = null
  entradaForm.motivo = ''
  errorInv.value = ''
  showEntradaModal.value = true
}
const guardarEntrada = async () => {
  if (guardandoInv.value) return
  const cant = Math.trunc(Number(entradaForm.cantidad))
  if (!Number.isFinite(cant) || cant <= 0) {
    errorInv.value = 'La cantidad debe ser un entero mayor a cero.'
    return
  }
  // Validación de id también aquí, independiente de las restricciones visuales.
  if (!idRealPieza(entradaPieza.value)) {
    errorInv.value = 'La pieza no tiene un identificador válido del servidor; no se puede registrar la entrada.'
    return
  }
  guardandoInv.value = true
  errorInv.value = ''
  try {
    await registrarEntradaStock(entradaPieza.value.id, { cantidad: cant, motivo: entradaForm.motivo })
    showEntradaModal.value = false
    emit('changed')
  } catch (err) {
    errorInv.value = extraerMensajeError(err, 'No se pudo registrar la entrada de stock.')
  } finally {
    guardandoInv.value = false
  }
}

const ctl = reactive({
  total: { sort: 'stock-desc', cat: '', view: 'list' },
  critico: { sort: 'stock-asc', cat: '', view: 'list' }
})

const sortOptions = [
  { value: 'stock-desc', label: 'Mayor a menor stock' },
  { value: 'stock-asc', label: 'Menor a mayor stock' },
  { value: 'cat', label: 'Categoría (A–Z)' },
  { value: 'name', label: 'Nombre (A–Z)' },
  { value: 'price-desc', label: 'Mayor precio' },
  { value: 'price-asc', label: 'Menor precio' }
]
const sorters = {
  'stock-desc': (a, b) => (Number(b.stock) || 0) - (Number(a.stock) || 0),
  'stock-asc': (a, b) => (Number(a.stock) || 0) - (Number(b.stock) || 0),
  cat: (a, b) => String(a.category || '').localeCompare(String(b.category || '')) || String(a.name || '').localeCompare(String(b.name || '')),
  name: (a, b) => String(a.name || '').localeCompare(String(b.name || '')),
  'price-desc': (a, b) => (Number(b.price) || 0) - (Number(a.price) || 0),
  'price-asc': (a, b) => (Number(a.price) || 0) - (Number(b.price) || 0)
}

const umbralCritico = (p) => Math.max(3, Number(p?.stockMinimo ?? 3) || 3)
const esCritico = (p) => (Number(p?.stock) || 0) <= umbralCritico(p)
const esMedio = (p) => {
  const s = Number(p?.stock) || 0
  return s > umbralCritico(p) && s <= 15
}

const categories = computed(() => [...new Set(props.products.map(p => String(p?.category || 'GENERAL').trim()).filter(Boolean))].sort())

const sortedProducts = computed(() => {
  const q = searchQuery.value.trim().toLowerCase()
  const list = q
    ? props.products.filter(p =>
        String(p?.name || '').toLowerCase().includes(q) ||
        String(p?.code || '').toLowerCase().includes(q) ||
        String(p?.category || '').toLowerCase().includes(q)
      )
    : props.products
  return [...list].sort(sorters['stock-asc'])
})

const panelList = (kind) => {
  const c = ctl[kind]
  let list = kind === 'critico' ? props.products.filter(esCritico) : props.products
  if (c.cat) list = list.filter(p => String(p?.category || '') === c.cat)
  return [...list].sort(sorters[c.sort])
}

const totalUnits = computed(() => props.products.reduce((a, p) => a + (Number(p?.stock) || 0), 0))
const criticalCount = computed(() => props.products.filter(esCritico).length)
const mediumCount = computed(() => props.products.filter(esMedio).length)
const inventoryValue = computed(() => props.products.reduce((a, p) => a + (Number(p?.price) || 0) * (Number(p?.stock) || 0), 0))

const valueByCategory = computed(() => {
  const map = {}
  props.products.forEach(p => {
    const cat = String(p?.category || 'GENERAL')
    map[cat] = (map[cat] || 0) + (Number(p?.price) || 0) * (Number(p?.stock) || 0)
  })
  const total = inventoryValue.value || 1
  return Object.entries(map)
    .map(([name, value]) => ({ name, value, pct: Math.round((value / total) * 100) }))
    .sort((a, b) => b.value - a.value)
})
const topByValue = computed(() => [...props.products].sort((a, b) => (Number(b?.price) || 0) * (Number(b?.stock) || 0) - (Number(a?.price) || 0) * (Number(a?.stock) || 0)).slice(0, 3))

const menuItems = computed(() => [
  { key: 'total', label: 'Total de repuestos', value: `${props.products.length} referencias · ${totalUnits.value} u.`, icon: Package, tone: 'orange' },
  { key: 'critico', label: 'Stock crítico', value: `${criticalCount.value} ${criticalCount.value === 1 ? 'ítem urgente' : 'ítems urgentes'}`, icon: AlertTriangle, tone: 'red' },
  { key: 'valor', label: 'Valor del inventario', value: `$ ${formatCOP(inventoryValue.value)}`, icon: DollarSign, tone: 'green' }
])
</script>

<style scoped>
.card { background-color: var(--bg-card); border: 1px solid var(--border-color); border-radius: 16px; padding: 24px; display: flex; flex-direction: column; gap: 22px; }
.inv-header { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 14px; }
.inv-left { display: flex; align-items: center; gap: 14px; }
.header-titles h3 { font-size: 17px; font-weight: 600; margin: 0 0 4px; }
.header-titles p { font-size: 12px; color: var(--text-secondary); margin: 0; }
.inv-controls { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.search-box { position: relative; display: flex; align-items: center; }
.search-ico { position: absolute; left: 12px; color: var(--text-secondary); }
.search-input { background-color: var(--input-bg); border: 1px solid var(--border-color); border-radius: 10px; padding: 8px 14px 8px 36px; color: var(--text-primary); font-size: 12px; outline: none; width: 220px; height: 40px; box-sizing: border-box; }
.search-input:focus { border-color: #E67E22; }
.view-toggle { display: flex; background: var(--input-bg); border: 1px solid var(--border-color); padding: 4px; border-radius: 10px; gap: 4px; height: 40px; box-sizing: border-box; align-items: center; }
.toggle-btn { background: transparent; border: none; color: var(--text-secondary); padding: 6px 12px; border-radius: 6px; font-size: 12px; cursor: pointer; display: flex; align-items: center; gap: 6px; transition: all 0.2s; }
.toggle-btn:hover { color: #E67E22; }
.toggle-btn.active { background-color: #E67E22; color: #FFFFFF; font-weight: 600; }
.empty { font-size: 13px; color: var(--text-secondary); margin: 0; }

/* BUG-12: gestión de inventario (Administrador) */
.inv-nueva-btn { display: inline-flex; align-items: center; gap: 6px; background: #E67E22; color: #fff; border: none; border-radius: 10px; padding: 8px 14px; font-size: 13px; font-weight: 600; cursor: pointer; }
.inv-nueva-btn:hover { background: #d46e16; }
.inv-admin { border-top: 1px solid var(--border-color); padding-top: 16px; display: flex; flex-direction: column; gap: 10px; }
.inv-admin-title { margin: 0; font-size: 14px; }
.inv-admin-table { display: flex; flex-direction: column; gap: 2px; font-size: 13px; overflow-x: auto; }
.inv-admin-row { display: grid; grid-template-columns: 1fr 2fr 1.2fr 0.7fr 0.6fr 1fr 1.6fr; gap: 8px; align-items: center; padding: 8px 10px; border-radius: 8px; min-width: 720px; }
.inv-admin-row:nth-child(even) { background: var(--input-bg); }
.inv-admin-head { font-weight: 700; color: var(--text-secondary); font-size: 11px; text-transform: uppercase; letter-spacing: 0.03em; }
.inv-admin-actions { display: flex; gap: 6px; flex-wrap: wrap; }
.inv-admin-actions button { display: inline-flex; align-items: center; gap: 4px; background: transparent; border: 1px solid var(--border-color); border-radius: 8px; padding: 4px 8px; font-size: 12px; cursor: pointer; color: var(--text-primary); }
.inv-admin-actions button:hover:not(:disabled) { border-color: #E67E22; color: #E67E22; }
.inv-admin-actions button:disabled { opacity: 0.4; cursor: not-allowed; }
.inv-sin-id { display: inline-flex; align-items: center; gap: 4px; font-size: 11px; color: #E74C3C; font-weight: 600; }
.inv-form { display: flex; flex-direction: column; gap: 4px; }
.inv-form label { font-size: 13px; font-weight: 600; color: var(--text-secondary); margin-top: 6px; }
.inv-input { background: var(--input-bg); color: var(--text-primary); border: 1px solid var(--border-color); border-radius: 10px; padding: 9px 12px; font-size: 14px; }
.inv-input:focus { outline: none; border-color: #E67E22; }
.inv-input:disabled { opacity: 0.6; }
.inv-hint { font-size: 12px; color: var(--text-secondary); margin: 4px 0 0; }
.inv-error { font-size: 13px; color: #ef4444; font-weight: 600; margin: 6px 0 0; }
.inv-btn { border-radius: 10px; padding: 9px 16px; font-size: 14px; font-weight: 600; cursor: pointer; border: 1px solid var(--border-color); }
.inv-btn:disabled { opacity: 0.5; cursor: default; }
.inv-btn.ghost { background: transparent; color: var(--text-secondary); }
.inv-btn.primary { background: #E67E22; border-color: #E67E22; color: #fff; }
</style>