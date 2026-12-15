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
          <span></span><span>Código</span><span>Nombre</span><span>Categoría</span><span>Stock</span><span>Mín</span><span>Precio</span><span>Acciones</span>
        </div>
        <div v-for="p in sortedProducts" :key="p.id ?? p.code" class="inv-admin-row">
          <span class="inv-admin-thumb"><img :src="p.imagen || PLACEHOLDER_PIEZA" :alt="p.name" loading="lazy" @error="usarPlaceholderSiFalla" /></span>
          <span>{{ p.code }}</span>
          <span>{{ p.name }}</span>
          <span>{{ p.category }}</span>
          <span>{{ p.stock }}</span>
          <span>{{ p.stockMinimo ?? '—' }}</span>
          <span>$ {{ formatCOP(p.price) }}</span>
          <span class="inv-admin-actions">
            <template v-if="idRealPieza(p)">
              <button type="button" @click="abrirEditarPieza(p)"><Pencil :size="13" /> Editar</button>
              <button type="button" @click="abrirEntrada(p)"><PackagePlus :size="13" /> Entrada</button>
              <button type="button" @click="abrirSalida(p)"><PackageMinus :size="13" /> Salida</button>
            </template>
            <span v-else class="inv-sin-id" title="El servidor no devolvió un identificador válido para esta pieza; no puede gestionarse.">
              <AlertTriangle :size="12" /> Sin id del servidor
            </span>
          </span>
        </div>
      </div>
    </div>

    <ProductDetailModal v-if="selected" :product="selected" @close="selected = null" />

    <BigModal v-if="showPiezaModal" :title="piezaEditando ? 'Editar pieza' : 'Nueva pieza'" :subtitle="piezaEditando ? 'Actualizar producto del inventario' : 'Registrar producto en el inventario'" @close="cerrarPiezaModal" wide>
      <div class="inv-modal-grid">
        <div class="inv-form">
          <label>Código (SKU) *</label>
          <input v-model="piezaForm.codigo" class="inv-input" :disabled="!!piezaEditando" />
          <label>Nombre *</label>
          <input v-model="piezaForm.nombre" class="inv-input" maxlength="80" />
          <label>Categoría *</label>
          <select v-model="piezaForm.categoria" class="inv-input">
            <option value="Repuesto">Repuesto</option>
            <option value="Accesorio">Accesorio</option>
          </select>
          <label>Sistema</label>
          <input v-model="piezaForm.sistema" class="inv-input" maxlength="40" placeholder="Ej: MOTOR, FRENOS…" />
          <template v-if="!piezaEditando">
            <label>Stock inicial</label>
            <input v-model.number="piezaForm.stock" type="number" min="0" class="inv-input" />
          </template>
          <p v-else class="inv-hint">El stock actual ({{ piezaEditando.stock }}) se ajusta con entradas/salidas, no desde la edición.</p>
          <div class="inv-row-2">
            <div>
              <label>Stock mínimo</label>
              <input v-model.number="piezaForm.stockMinimo" type="number" min="0" class="inv-input" />
            </div>
            <div>
              <label>Stock máximo</label>
              <input v-model.number="piezaForm.stockMaximo" type="number" min="1" class="inv-input" placeholder="Opcional" />
            </div>
          </div>
          <p class="inv-hint">
            {{ piezaEditando
              ? 'Si dejas el stock máximo vacío, el servidor conserva el máximo anterior.'
              : 'Si dejas el stock máximo vacío, el servidor asigna 50 por defecto.' }}
          </p>
          <label>Precio</label>
          <input v-model.number="piezaForm.precio" type="number" min="0" class="inv-input" />
        </div>

        <div class="inv-img-col">
          <label>Imagen del producto (opcional)</label>
          <div
            class="inv-dropzone"
            :class="{ 'is-drag': arrastrando, 'has-img': !!imagenPreview }"
            @dragover.prevent="arrastrando = true"
            @dragleave.prevent="arrastrando = false"
            @drop.prevent="onDropImagen"
          >
            <template v-if="imagenPreview">
              <img :src="imagenPreview" alt="Vista previa de la pieza" class="inv-img-preview" />
              <div class="inv-img-actions">
                <button type="button" :disabled="subiendoImagen || guardandoInv" @click="abrirSelectorImagen">Reemplazar</button>
                <button type="button" class="danger" :disabled="subiendoImagen || guardandoInv" @click="retirarImagen">Retirar</button>
              </div>
            </template>
            <template v-else>
              <ImagePlus :size="34" class="inv-drop-ico" />
              <p class="inv-drop-title">Arrastra una imagen aquí</p>
              <p class="inv-drop-sub">o selecciona un archivo</p>
              <button type="button" class="inv-btn primary sm" :disabled="subiendoImagen || guardandoInv" @click="abrirSelectorImagen">Seleccionar imagen</button>
              <p class="inv-drop-hint">JPG, PNG, WEBP · Máx. 2 MB</p>
            </template>
          </div>
          <p v-if="subiendoImagen" class="inv-img-state">Subiendo imagen…</p>
          <p v-if="errorImagen" class="inv-error" role="alert">{{ errorImagen }}</p>
          <input ref="inputImagen" type="file" accept="image/jpeg,image/png,image/webp" class="inv-file-hidden" @change="onSeleccionImagen" />
        </div>
      </div>
      <p v-if="errorInv" class="inv-error inv-error-foot" role="alert">{{ errorInv }}</p>
      <template #footer>
        <button type="button" class="inv-btn ghost" :disabled="guardandoInv || subiendoImagen" @click="cerrarPiezaModal">Cancelar</button>
        <button type="button" class="inv-btn primary" :disabled="guardandoInv || subiendoImagen" @click="guardarPieza">{{ subiendoImagen ? 'Subiendo imagen…' : (guardandoInv ? 'Guardando…' : 'Guardar pieza') }}</button>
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
        <input v-model.number="entradaForm.cantidad" type="number" min="1" step="1" class="inv-input" />
        <p v-if="errorInv" class="inv-error" role="alert">{{ errorInv }}</p>
      </div>
      <template #footer>
        <button type="button" class="inv-btn ghost" :disabled="guardandoInv" @click="showEntradaModal = false">Cancelar</button>
        <button type="button" class="inv-btn primary" :disabled="guardandoInv" @click="guardarEntrada">{{ guardandoInv ? 'Registrando…' : 'Registrar entrada' }}</button>
      </template>
    </BigModal>

    <BigModal
      v-if="showSalidaModal"
      title="Salida de stock"
      :subtitle="salidaPieza ? (salidaPieza.name + ' · stock actual ' + salidaPieza.stock) : ''"
      @close="showSalidaModal = false"
    >
      <div class="inv-form">
        <label>Cantidad a retirar *</label>
        <input v-model.number="salidaForm.cantidad" type="number" min="1" step="1" class="inv-input" />
        <p v-if="errorInv" class="inv-error" role="alert">{{ errorInv }}</p>
      </div>
      <template #footer>
        <button type="button" class="inv-btn ghost" :disabled="guardandoInv" @click="showSalidaModal = false">Cancelar</button>
        <button type="button" class="inv-btn primary" :disabled="guardandoInv" @click="guardarSalida">{{ guardandoInv ? 'Registrando…' : 'Registrar salida' }}</button>
      </template>
    </BigModal>
  </section>
</template>

<script setup>
import { ref, reactive, computed, onUnmounted } from 'vue'
import { Package, AlertTriangle, DollarSign, Search, List, LayoutGrid, Plus, Pencil, PackagePlus, PackageMinus, ImagePlus } from 'lucide-vue-next'
import MetricsMenu from './MetricsMenu.vue'
import ProductCollection from './ProductCollection.vue'
import ProductDetailModal from './ProductDetailModal.vue'
import BigModal from './BigModal.vue'
import { formatCOP } from '../data/productos'
import { crearPiezaInventario, actualizarPiezaInventario, registrarEntradaStock, registrarSalidaStock } from '../services/inventarioService'
import { subirImagenPieza, validarImagenPieza } from '../services/cloudinaryService'
import { PLACEHOLDER_PIEZA, usarPlaceholderSiFalla } from '../utils/placeholderPieza'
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
// TipoPieza admite solo 'Repuesto' y 'Accesorio'.
const categoriaOpcion = (c) => {
  const u = String(c || '').trim().toUpperCase()
  return u === 'ACCESORIO' ? 'Accesorio' : 'Repuesto'
}
const defaultPiezaForm = () => ({ codigo: '', nombre: '', categoria: 'Repuesto', sistema: '', stock: 0, stockMinimo: 3, stockMaximo: null, precio: 0 })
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

// --- Imagen de la pieza (Cloudinary) ---
const inputImagen = ref(null)
const arrastrando = ref(false)
const imagenFile = ref(null)          // archivo nuevo seleccionado (File) pendiente de subir
const imagenPreview = ref('')         // url de vista previa (blob local o url existente)
const imagenUrlExistente = ref('')    // url ya persistida (en edición)
const imagenSubidaUrl = ref('')       // cache de la url subida, para reutilizar en reintentos
const imagenRetirada = ref(false)     // true = retirar explícitamente la imagen
const subiendoImagen = ref(false)
const errorImagen = ref('')

const revocarPreview = () => {
  if (imagenPreview.value && imagenPreview.value.startsWith('blob:')) URL.revokeObjectURL(imagenPreview.value)
}
onUnmounted(revocarPreview)
const resetImagen = (urlExistente = '') => {
  revocarPreview()
  imagenFile.value = null
  imagenUrlExistente.value = urlExistente || ''
  imagenPreview.value = urlExistente || ''
  imagenSubidaUrl.value = ''
  imagenRetirada.value = false
  arrastrando.value = false
  errorImagen.value = ''
}
const abrirSelectorImagen = () => { errorImagen.value = ''; inputImagen.value?.click() }
const aplicarArchivoImagen = (archivo) => {
  const motivo = validarImagenPieza(archivo)
  if (motivo) { errorImagen.value = motivo; return }
  revocarPreview()
  imagenFile.value = archivo
  imagenPreview.value = URL.createObjectURL(archivo)
  imagenSubidaUrl.value = ''   // archivo nuevo: se debe subir de nuevo
  imagenRetirada.value = false
  errorImagen.value = ''
}
const onSeleccionImagen = (e) => { const f = e.target.files?.[0]; if (f) aplicarArchivoImagen(f); e.target.value = '' }
const onDropImagen = (e) => { arrastrando.value = false; const f = e.dataTransfer?.files?.[0]; if (f) aplicarArchivoImagen(f) }
const retirarImagen = () => {
  revocarPreview()
  imagenFile.value = null
  imagenPreview.value = ''
  imagenSubidaUrl.value = ''
  imagenRetirada.value = true
  errorImagen.value = ''
}

const abrirCrearPieza = () => {
  piezaEditando.value = null
  Object.assign(piezaForm, defaultPiezaForm())
  resetImagen('')
  errorInv.value = ''
  showPiezaModal.value = true
}
const abrirEditarPieza = (p) => {
  if (!idRealPieza(p)) return
  piezaEditando.value = p
  Object.assign(piezaForm, {
    codigo: p.code || p.codigo || '',
    nombre: p.name || p.nombre || '',
    categoria: categoriaOpcion(p.category || p.categoria),
    sistema: p.sistema || '',
    stock: Number(p.stock) || 0,
    stockMinimo: Number(p.stockMinimo ?? 3) || 0,
    // Se toma el stockMaximo real del backend (p.raw), no el derivado del normalizador, para
    // conservar null cuando no está definido.
    stockMaximo: (Number.isInteger(Number(p.raw?.stockMaximo)) && Number(p.raw.stockMaximo) > 0) ? Number(p.raw.stockMaximo) : null,
    precio: Number(p.price ?? p.precio ?? 0) || 0
  })
  resetImagen(p.imagenUrl || p.imagen || '')
  errorInv.value = ''
  showPiezaModal.value = true
}

// Resuelve qué imagenUrl enviar al backend según el estado de la imagen.
// - archivo nuevo  -> sube a Cloudinary (reutiliza la URL ya subida si es un reintento)
// - retirada       -> null
// - edición sin cambio -> conserva la URL existente
// - creación sin imagen -> null
const resolverImagenUrl = async () => {
  if (imagenFile.value) {
    if (!imagenSubidaUrl.value) {
      subiendoImagen.value = true
      try {
        imagenSubidaUrl.value = await subirImagenPieza(imagenFile.value)
      } finally {
        subiendoImagen.value = false
      }
    }
    return imagenSubidaUrl.value
  }
  if (imagenRetirada.value) return null
  if (piezaEditando.value) return imagenUrlExistente.value || null
  return null
}

const guardarPieza = async () => {
  if (guardandoInv.value || subiendoImagen.value) return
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
  errorImagen.value = ''
  try {
    // 1) Subir imagen si aplica (no se notifica éxito hasta persistir en el backend).
    const imagenUrl = await resolverImagenUrl()

    // 2) Persistir la pieza incluyendo imagenUrl.
    if (piezaEditando.value) {
      // En edición NO se modifica el stock: se conserva el actual de la pieza.
      // Se conservan 'sistema' e 'imagenUrl' de la pieza.
      await actualizarPiezaInventario(piezaEditando.value.id, {
        codigo: piezaForm.codigo,
        nombre: piezaForm.nombre,
        categoria: piezaForm.categoria,
        sistema: piezaForm.sistema,
        stock: Number(piezaEditando.value.stock) || 0,
        stockMinimo: piezaForm.stockMinimo,
        stockMaximo: piezaForm.stockMaximo,
        precio: piezaForm.precio,
        imagenUrl
      })
    } else {
      await crearPiezaInventario({
        codigo: piezaForm.codigo,
        nombre: piezaForm.nombre,
        categoria: piezaForm.categoria,
        sistema: piezaForm.sistema,
        stock: piezaForm.stock,
        stockMinimo: piezaForm.stockMinimo,
        stockMaximo: piezaForm.stockMaximo,
        precio: piezaForm.precio,
        imagenUrl
      })
    }
    revocarPreview()
    showPiezaModal.value = false
    emit('changed')
  } catch (err) {
    // Se conserva el formulario y, si la imagen ya se subió (imagenSubidaUrl), se reutilizará
    // en el reintento sin volver a subirla.
    errorInv.value = extraerMensajeError(err, 'No se pudo guardar la pieza.')
  } finally {
    guardandoInv.value = false
  }
}
// Cierre seguro del modal de pieza: bloquea el cierre durante el guardado/subida y libera
// la URL temporal de la vista previa.
const cerrarPiezaModal = () => {
  if (guardandoInv.value || subiendoImagen.value) return
  revocarPreview()
  showPiezaModal.value = false
}

const abrirEntrada = (p) => {
  if (!idRealPieza(p)) return
  entradaPieza.value = p
  entradaForm.cantidad = null
  errorInv.value = ''
  showEntradaModal.value = true
}
const guardarEntrada = async () => {
  if (guardandoInv.value) return
  const cant = Number(entradaForm.cantidad)
  if (!Number.isInteger(cant) || cant <= 0) {
    errorInv.value = 'La cantidad debe ser un número entero mayor a cero.'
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
    await registrarEntradaStock(entradaPieza.value.id, { cantidad: cant })
    showEntradaModal.value = false
    emit('changed')
  } catch (err) {
    errorInv.value = extraerMensajeError(err, 'No se pudo registrar la entrada de stock.')
  } finally {
    guardandoInv.value = false
  }
}

// Salida de stock (POST /piezas/{id}/salidas, disponible tras el #89).
const showSalidaModal = ref(false)
const salidaPieza = ref(null)
const salidaForm = reactive({ cantidad: null })
const abrirSalida = (p) => {
  if (!idRealPieza(p)) return
  salidaPieza.value = p
  salidaForm.cantidad = null
  errorInv.value = ''
  showSalidaModal.value = true
}
const guardarSalida = async () => {
  if (guardandoInv.value) return
  const cant = Number(salidaForm.cantidad)
  if (!Number.isInteger(cant) || cant <= 0) {
    errorInv.value = 'La cantidad debe ser un número entero mayor a cero.'
    return
  }
  if (!idRealPieza(salidaPieza.value)) {
    errorInv.value = 'La pieza no tiene un identificador válido del servidor; no se puede registrar la salida.'
    return
  }
  const disponible = Number(salidaPieza.value?.stock) || 0
  if (cant > disponible) {
    errorInv.value = `No hay stock suficiente: disponible ${disponible}.`
    return
  }
  guardandoInv.value = true
  errorInv.value = ''
  try {
    await registrarSalidaStock(salidaPieza.value.id, { cantidad: cant })
    showSalidaModal.value = false
    emit('changed')
  } catch (err) {
    errorInv.value = extraerMensajeError(err, 'No se pudo registrar la salida de stock.')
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
.inv-admin-row { display: grid; grid-template-columns: 48px 1fr 2fr 1.2fr 0.7fr 0.6fr 1fr 1.6fr; gap: 8px; align-items: center; padding: 8px 10px; border-radius: 8px; min-width: 760px; }
.inv-admin-thumb { width: 40px; height: 40px; border-radius: 8px; overflow: hidden; background: var(--bg-card); border: 1px solid var(--border-color); }
.inv-admin-thumb img { width: 100%; height: 100%; object-fit: cover; }
.inv-admin-row:nth-child(even) { background: var(--input-bg); }
.inv-admin-head { font-weight: 700; color: var(--text-secondary); font-size: 11px; text-transform: uppercase; letter-spacing: 0.03em; }
.inv-admin-actions { display: flex; gap: 6px; flex-wrap: wrap; }
.inv-admin-actions button { display: inline-flex; align-items: center; gap: 4px; background: transparent; border: 1px solid var(--border-color); border-radius: 8px; padding: 4px 8px; font-size: 12px; cursor: pointer; color: var(--text-primary); }
.inv-admin-actions button:hover:not(:disabled) { border-color: #E67E22; color: #E67E22; }
.inv-admin-actions button:disabled { opacity: 0.4; cursor: not-allowed; }
.inv-sin-id { display: inline-flex; align-items: center; gap: 4px; font-size: 11px; color: #E74C3C; font-weight: 600; }
.inv-form { display: flex; flex-direction: column; gap: 4px; }
.inv-row-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.inv-row-2 > div { display: flex; flex-direction: column; gap: 4px; }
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
.inv-btn.primary.sm { padding: 7px 14px; font-size: 13px; }

/* BUG-12 imágenes: modal de pieza con sección de imagen */
.inv-modal-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 20px; align-items: start; }
.inv-img-col { display: flex; flex-direction: column; gap: 6px; }
.inv-img-col > label { font-size: 13px; font-weight: 600; color: var(--text-secondary); }
.inv-dropzone { border: 2px dashed var(--border-color); border-radius: 14px; padding: 18px; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 6px; text-align: center; min-height: 230px; }
.inv-dropzone.is-drag { border-color: #E67E22; background: rgba(230, 126, 34, 0.06); }
.inv-drop-ico { color: #E67E22; }
.inv-drop-title { font-size: 16px; font-weight: 600; margin: 2px 0 0; }
.inv-drop-sub { font-size: 13px; color: var(--text-secondary); margin: 0; }
.inv-drop-hint { font-size: 12px; color: var(--text-secondary); margin: 6px 0 0; }
.inv-img-preview { max-width: 100%; max-height: 200px; border-radius: 10px; object-fit: contain; }
.inv-img-actions { display: flex; gap: 8px; margin-top: 10px; }
.inv-img-actions button { background: transparent; border: 1px solid var(--border-color); border-radius: 8px; padding: 5px 12px; font-size: 12px; cursor: pointer; color: var(--text-primary); }
.inv-img-actions button.danger { color: #E74C3C; border-color: rgba(231, 76, 60, 0.4); }
.inv-img-actions button:disabled { opacity: 0.5; cursor: default; }
.inv-img-state { font-size: 12px; color: #E67E22; font-weight: 600; margin: 6px 0 0; }
.inv-file-hidden { display: none; }
.inv-error-foot { margin-top: 12px; }
@media (max-width: 620px) { .inv-modal-grid { grid-template-columns: 1fr; } }
</style>