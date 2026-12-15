<template>
  <AppShell
    :isDarkMode="isDarkMode"
    :navItems="navItems"
    :activeKey="activeTab"
    title="Panel de Ventas y Atención al Cliente"
    @navigate="activeTab = $event"
    @toggle-theme="$emit('toggle-theme')"
    @logout="$emit('change-view', 'login')"
  >
    <section class="card main-card">
      <div class="main-header">
        <div class="header-left">
          <MetricsMenu :items="menuItems">
            <template #ventas>
              <div class="mm-seg">
                <button v-for="p in periods" :key="p.value" :class="{ active: salesPeriod === p.value }" @click="salesPeriod = p.value">{{ p.label }}</button>
              </div>
              <div class="mm-stats">
                <div class="mm-stat"><span>Ventas</span><strong class="mm-green">{{ periodSales.length }}</strong></div>
                <div class="mm-stat"><span>Total del periodo</span><strong class="mm-orange">$ {{ formatCOP(sumSales(periodSales)) }}</strong></div>
              </div>
              <div class="mm-list">
                <div v-for="s in periodSales" :key="s.id" class="mm-row">
                  <div class="mm-row-main"><strong>{{ clientDisplay(s.client) }}</strong><small>{{ s.code }} · {{ fmtDate(s.date) }} {{ s.time }} · {{ saleSummary(s) }}</small></div>
                  <div class="mm-row-end mm-green">$ {{ formatCOP(s.total) }}<small>{{ s.method }}</small></div>
                </div>
              </div>
              <p v-if="!periodSales.length" class="mm-empty">No hay ventas en este periodo.</p>
            </template>

            <template #total>
              <div class="mm-seg">
                <button v-for="p in periods" :key="p.value" :class="{ active: totalGroup === p.value }" @click="totalGroup = p.value">Por {{ p.label.toLowerCase() }}</button>
              </div>
              <div class="mm-stats">
                <div class="mm-stat"><span>Total vendido</span><strong class="mm-orange">$ {{ formatCOP(sumSales(sales)) }}</strong></div>
                <div class="mm-stat"><span>Ventas registradas</span><strong>{{ sales.length }}</strong></div>
              </div>

              <div class="mm-list">
                <div v-for="g in groupedTotals" :key="g.key" class="mm-row">
                  <div class="mm-row-main">
                    <strong>{{ g.label }}</strong>
                    <div class="mm-bar"><i :style="{ width: g.pct + '%', background: '#E67E22' }"></i></div>
                  </div>
                  <div class="mm-row-end">$ {{ formatCOP(g.total) }}<small>{{ g.count }} {{ g.count === 1 ? 'venta' : 'ventas' }}</small></div>
                </div>
              </div>
            </template>

            <template #info>
              <div class="mm-toolbar">
                <div class="mm-field">
                  <label>Disponibilidad</label>
                  <select v-model="infoAvail" class="mm-select">
                    <option value="all">Todos los repuestos</option>
                    <option value="danger">Stock Bajo</option>
                    <option value="warning">Stock Medio</option>
                    <option value="success">Stock Alto</option>
                  </select>
                </div>
                <div class="mm-field">
                  <label>Ordenar por</label>
                  <select v-model="infoSort" class="mm-select">
                    <option value="stock-asc">Menor cantidad disponible</option>
                    <option value="stock-desc">Mayor cantidad disponible</option>
                    <option value="sold-desc">Más vendido</option>
                    <option value="sold-asc">Menos vendido</option>
                  </select>
                </div>
              </div>
              <div class="mm-list">
                <button v-for="p in infoList" :key="p.code" class="mm-row" @click="selectedProduct = p">
                  <div class="mm-row-main">
                    <strong>{{ p.name }}</strong>
                    <small>{{ p.category }} · Stock {{ p.stock }} de {{ p.maxStock }} · Vendidos {{ p.sold }}</small>
                  </div>
                  <div class="mm-row-end"><span :class="['mm-tag', stockLevel(p.stock)]">{{ stockLabel(p.stock) }}</span></div>
                  <div class="mm-mini-bar"><i :style="{ width: stockPct(p), background: stockColor(p.stock) }"></i></div>
                </button>
              </div>
              <p v-if="!infoList.length" class="mm-empty">No hay repuestos con ese filtro.</p>
            </template>
          </MetricsMenu>

          <div class="header-titles">
            <h3>{{ tabInfo.title }}</h3>
            <p>{{ tabInfo.sub }}</p>
          </div>
        </div>

        <div class="controls">
          <div class="search-box">
            <Search :size="16" class="search-ico" />
            <input v-model="search[activeTab]" type="text" :placeholder="tabInfo.placeholder" class="search-input" />
          </div>
          <div v-if="activeTab !== 'ventas'" class="view-toggle">
            <button :class="['toggle-btn', { active: views[activeTab] === 'list' }]" @click="views[activeTab] = 'list'"><List :size="15" /><span>Lista</span></button>
            <button :class="['toggle-btn', { active: views[activeTab] === 'cards' }]" @click="views[activeTab] = 'cards'"><LayoutGrid :size="15" /><span>Tarjetas</span></button>
          </div>
          <button v-if="activeTab === 'ventas'" class="btn-primary" @click="openSaleModal()"><PlusCircle :size="16" /><span>Añadir nueva venta</span></button>
          <button v-if="activeTab === 'clientes'" class="btn-primary" @click="openClientModal"><UserPlus :size="16" /><span>Nuevo cliente</span></button>
          <button v-if="activeTab === 'citas'" class="btn-primary" @click="openCitaModal"><CalendarPlus :size="16" /><span>Agendar cita</span></button>
          <button class="btn-primary" @click="showNuevaOrden = true"><PlusCircle :size="16" /><span>Nueva orden de servicio</span></button>
        </div>
      </div>

      <template v-if="activeTab === 'ventas'">
        <p v-if="!filteredSales.length" class="empty">{{ todaySales.length ? 'No hay ventas que coincidan con la búsqueda.' : 'Aún no registras ventas hoy. Usa "Añadir nueva venta" para empezar.' }}</p>
        <div class="big-list">
          <div v-for="s in filteredSales" :key="s.id" class="big-row">
            <div class="big-main">
              <span class="big-code">{{ s.code }} · {{ s.time }}</span>
              <h4>{{ clientDisplay(s.client) }}</h4>
              <span class="big-sub">{{ saleSummary(s) }}</span>
            </div>
            <div class="big-end"><span class="method-badge">{{ s.method }}</span><strong class="money">$ {{ formatCOP(s.total) }}</strong></div>
          </div>
        </div>
      </template>

      <template v-else-if="activeTab === 'catalogo'">
        <p v-if="!filteredCatalog.length" class="empty">No hay repuestos que coincidan con la búsqueda.</p>
        <ProductCollection :items="filteredCatalog" :view="views.catalogo" actionLabel="Vender" :actionIcon="ShoppingCart" @open="selectedProduct = $event" @action="openSaleModal($event.code)" />
      </template>

      <template v-else-if="activeTab === 'clientes'">
        <p v-if="!filteredClients.length" class="empty">No hay clientes que coincidan con la búsqueda.</p>
        <div v-if="views.clientes === 'list'" class="big-list">
          <div v-for="c in filteredClients" :key="c.id" class="big-row clickable" tabindex="0" @click="selectedClient = c" @keydown.enter="selectedClient = c">
            <div class="big-avatar">{{ initials(c?.name || c?.nombre || '') }}</div>
            <div class="big-main">
              <h4>{{ c?.name || c?.nombre || 'Sin nombre' }}</h4>
              <span class="big-sub">CC {{ c?.documento || '—' }} · {{ c?.phone || 'Sin teléfono' }}</span>
            </div>
            <div class="big-end">
              <strong>{{ c?.motosError ? 'Error al cargar motos' : (c?.moto || 'Sin moto') }}</strong>
              <span v-if="!c?.motosError && c?.placa" class="big-sub">{{ c.placa }}</span>
              <span v-if="c?.motos && c.motos.length > 1" class="big-sub">+{{ c.motos.length - 1 }} más</span>
            </div>
            <button type="button" class="card-moto-btn" @click.stop="selectedClient = c"><Plus :size="14" /><span>Motos</span></button>
          </div>
        </div>
        <div v-else class="big-grid">
          <div v-for="c in filteredClients" :key="c.id" class="big-card clickable" tabindex="0" @click="selectedClient = c" @keydown.enter="selectedClient = c">
            <div class="big-avatar lg">{{ initials(c?.name || c?.nombre || '') }}</div>
            <h4>{{ c?.name || c?.nombre || 'Sin nombre' }}</h4>
            <span class="big-sub">CC {{ c?.documento || '—' }}</span>
            <span class="big-sub">{{ c?.phone || 'Sin teléfono' }}</span>
            <span class="big-chip"><template v-if="c?.motosError">Error al cargar motos</template><template v-else>{{ c?.moto || 'Sin moto' }}<template v-if="c?.placa"> · {{ c.placa }}</template><template v-if="c?.motos && c.motos.length > 1"> · +{{ c.motos.length - 1 }} más</template></template></span>
            <button type="button" class="card-moto-btn" @click.stop="selectedClient = c"><Plus :size="14" /><span>Editar / Motos</span></button>
          </div>
        </div>
      </template>

      <template v-else-if="activeTab === 'citas'">
        <p v-if="citasError" class="empty cita-error">{{ citasError }}</p>
        <p v-else-if="!citas.length" class="empty">La agenda está vacía.</p>
        <p v-else-if="!filteredCitas.length" class="empty">No hay citas que coincidan con la búsqueda.</p>
        <div v-if="views.citas === 'list'" class="big-list">
          <div v-for="c in filteredCitas" :key="c.id" class="big-row clickable" tabindex="0" @click="selectedCita = c" @keydown.enter="selectedCita = c">
            <div class="big-time">
              <span>{{ formatHour(c.time24) }}</span>
              <small class="cita-date-sub">{{ fmtDate(c.date) }}</small>
            </div>
            <div class="big-main"><h4>{{ c.cliente }}</h4><span class="big-sub">{{ c.moto }} · {{ fmtDate(c.date) }}</span></div>
            <div class="big-end"><strong class="plate">{{ c.placa }}</strong><span :class="['status-pill', citaEstadoClass(c)]">{{ citaEstadoLabel(c) }}</span></div>
          </div>
        </div>
        <div v-else class="big-grid">
          <div v-for="c in filteredCitas" :key="c.id" class="big-card clickable" tabindex="0" @click="selectedCita = c" @keydown.enter="selectedCita = c">
            <span :class="['status-pill right', citaEstadoClass(c)]">{{ citaEstadoLabel(c) }}</span>
            <span class="big-time-lg">{{ formatHour(c.time24) }}</span>
            <span class="big-chip">{{ fmtDate(c.date) }}</span>
            <h4>{{ c.cliente }}</h4>
            <span class="big-sub">Moto: {{ c.moto }}</span>
            <strong class="plate">Placa: {{ c.placa }}</strong>
          </div>
        </div>
      </template>
    </section>

    <ProductDetailModal v-if="selectedProduct" :product="selectedProduct" @close="selectedProduct = null">
      <template #actions>
        <button class="btn-primary big" :disabled="selectedProduct.stock === 0" @click="sellFromDetail(selectedProduct.code)"><ShoppingCart :size="16" /><span>{{ selectedProduct.stock === 0 ? 'Sin stock' : 'Vender' }}</span></button>
      </template>
    </ProductDetailModal>

    <BigModal v-if="selectedClient" :title="selectedClient.name" :subtitle="'Cliente · CC ' + (selectedClient.documento || '—')" wide @close="selectedClient = null">
      <div class="detail-top">
        <div class="big-avatar xl">{{ initials(selectedClient.name) }}</div>
        <div class="detail-grid">
          <div><span>Cédula</span><strong>{{ selectedClient.documento || '—' }}</strong></div>
          <div><span>Teléfono</span><strong>{{ selectedClient.phone || '—' }}</strong></div>
          <div><span>Moto</span><strong>{{ selectedClient.moto || 'Sin moto' }}</strong></div>
          <div><span>Placa</span><strong>{{ selectedClient.placa || '—' }}</strong></div>
        </div>
      </div>
      <h4 class="mm-section-title">Motocicletas registradas</h4>
      <div class="mm-list">
        <div v-for="m in motosCliente" :key="m.id" class="mm-row">
          <div class="mm-row-main"><strong>{{ m.label }}</strong><small>Placa: {{ m.placa }}</small></div>
        </div>
        <p v-if="cargandoMotos" class="mm-empty">Cargando motos…</p>
        <p v-else-if="!motosCliente.length" class="mm-empty">Sin motocicletas registradas.</p>
      </div>
      <div class="moto-add">
        <input v-model="motoForm.marca" type="text" maxlength="50" placeholder="Marca (ej: Yamaha)" class="form-input" />
        <input v-model="motoForm.modelo" type="text" maxlength="50" placeholder="Modelo (ej: FZ 25)" class="form-input" />
        <input v-model="motoForm.placa" type="text" maxlength="10" placeholder="Placa (ej: ABC12D)" class="form-input" />
        <button type="button" class="btn-save" :disabled="guardandoMoto" @click="agregarMotoACliente">Agregar</button>
      </div>
      <p v-if="motoError" class="form-error">{{ motoError }}</p>
      <div class="mm-stats">
        <div class="mm-stat"><span>Compras</span><strong>{{ clientSales.length }}</strong></div>
        <div class="mm-stat"><span>Total comprado</span><strong class="mm-green">$ {{ formatCOP(sumSales(clientSales)) }}</strong></div>
        <div class="mm-stat"><span>Última compra</span><strong style="font-size:15px">{{ clientSales.length ? fmtDate(clientSales[0].date) : '—' }}</strong></div>
      </div>
      <h4 class="mm-section-title">Historial de compras</h4>
      <div class="mm-list">
        <div v-for="s in clientSales" :key="s.id" class="mm-row">
          <div class="mm-row-main"><strong>{{ s.code }} · {{ fmtDate(s.date) }}</strong><small>{{ saleSummary(s) }}</small></div>
          <div class="mm-row-end mm-green">$ {{ formatCOP(s.total) }}</div>
        </div>
      </div>
      <p v-if="!clientSales.length" class="mm-empty">Este cliente aún no tiene compras registradas.</p>
      <template #footer>
        <button class="btn-primary" @click="sellToClient(selectedClient.id)"><ShoppingCart :size="16" /><span>Nueva venta para este cliente</span></button>
      </template>
    </BigModal>

    <BigModal v-if="selectedCita" :title="'Cita de ' + selectedCita.cliente" :subtitle="fmtDate(selectedCita.date) + ' · ' + formatHour(selectedCita.time24) + ' · Recepción de motocicleta'" @close="selectedCita = null">
      <div class="detail-grid single">
        <div><span>Fecha</span><strong>{{ fmtDate(selectedCita.date) }}</strong></div>
        <div><span>Hora</span><strong>{{ formatHour(selectedCita.time24) }}</strong></div>
        <div><span>Cliente</span><strong>{{ selectedCita.cliente }}</strong></div>
        <div><span>Teléfono</span><strong>{{ citaClientPhone(selectedCita) }}</strong></div>
        <div><span>Moto</span><strong>{{ selectedCita.moto }}</strong></div>
        <div><span>Placa</span><strong>{{ selectedCita.placa }}</strong></div>
        <div><span>Estado</span><strong :class="citaEstadoClass(selectedCita)">{{ citaEstadoLabel(selectedCita) }}</strong></div>
        <div v-if="selectedCita.observaciones"><span>Observaciones</span><strong>{{ selectedCita.observaciones }}</strong></div>
      </div>
      <p v-if="citaDetalleError" class="form-error">{{ citaDetalleError }}</p>
      <div v-if="transicionesCita(selectedCita).length" class="cita-acciones">
        <button
          v-for="t in transicionesCita(selectedCita)"
          :key="t.estado"
          class="btn-action"
          :disabled="cambiandoEstadoCita"
          @click="cambiarEstadoDeCita(selectedCita, t.estado)"
        >{{ cambiandoEstadoCita ? 'Guardando…' : t.label }}</button>
      </div>
    </BigModal>

    <div v-if="showSaleModal" class="modal-overlay">
      <div class="modal-card modal-wide">
        <div class="modal-header"><h3>Añadir nueva venta</h3><button class="close-btn" aria-label="Cerrar" @click="showSaleModal = false"><X :size="18" /></button></div>
        <div class="modal-body">
          <div class="form-group">
            <label>Cliente</label>
            <div style="display:flex;align-items:center;gap:8px;margin-bottom:8px;">
              <input id="reqFacturaCliente" v-model="requiereFacturaCliente" type="checkbox" />
              <label for="reqFacturaCliente" style="margin:0;cursor:pointer;">Factura a nombre de cliente registrado (por defecto: Consumidor Final)</label>
            </div>
            <template v-if="requiereFacturaCliente">
              <input v-model="clientSearch" type="text" placeholder="Buscar cliente por nombre o cédula..." class="form-input" style="margin-bottom:6px;" />
              <select v-model="saleForm.clientId" class="form-input">
                <option value="" disabled>Selecciona un cliente registrado</option>
                <option v-for="c in filteredSaleClients" :key="c.id" :value="c.id">{{ c.name }} - CC {{ c.documento }}</option>
              </select>
            </template>
            <div v-else class="form-input" style="opacity:0.85;">Consumidor Final</div>
          </div>
          <div class="add-line-row">
            <div class="form-group grow">
              <label>Repuesto</label>
              <select v-model="saleForm.productCode" class="form-input">
                <option value="" disabled>Selecciona un repuesto</option>
                <option v-for="p in products" :key="p.code" :value="p.code" :disabled="remainingStock(p.code) <= 0">
                  {{ p.name }} - $ {{ formatCOP(p.price) }} (Disp.: {{ remainingStock(p.code) }} u. | En ticket: {{ inCartQty(p.code) }}/{{ p.stock }} u.)
                </option>
              </select>
            </div>
            <div class="form-group qty-group"><label>Cant.</label><input v-model.number="saleForm.qty" type="number" min="1" :max="Math.max(1, remainingStock(saleForm.productCode))" class="form-input" /></div>
            <button type="button" class="btn-add-line" aria-label="Agregar a la venta" :disabled="!canAddSelectedLine" @click="addLine"><Plus :size="16" /></button>
          </div>
          <p v-if="saleError" class="form-error">{{ saleError }}</p>

          <div class="cart-box">
            <p v-if="!cartLines.length" class="cart-empty">Aún no agregas repuestos a esta venta.</p>
            <div v-for="line in cartLines" :key="line.code" class="cart-line">
              <div class="cart-line-info">
                <strong>{{ line.name }}</strong>
                <span>$ {{ formatCOP(line.price) }} c/u · {{ line.qty }}/{{ stockOf(line.code) }} u.</span>
              </div>
              <div class="cart-qty">
                <button type="button" aria-label="Quitar una unidad" @click="changeQty(line, -1)"><Minus :size="12" /></button>
                <span>{{ line.qty }}</span>
                <button type="button" aria-label="Agregar una unidad" :disabled="line.qty >= stockOf(line.code)" @click="changeQty(line, 1)"><Plus :size="12" /></button>
              </div>
              <span class="cart-line-total">$ {{ formatCOP(line.qty * line.price) }}</span>
              <button type="button" class="cart-remove" aria-label="Eliminar línea" @click="removeLine(line)"><Trash2 :size="14" /></button>
            </div>
          </div>

          <div class="cart-total-row"><span>Total a cobrar</span><strong>$ {{ formatCOP(cartTotal) }}</strong></div>
          <div class="modal-actions">
            <button type="button" class="btn-cancel" @click="showSaleModal = false">Cancelar</button>
            <button type="button" class="btn-save" :disabled="!cartLines.length" @click="confirmSale">Registrar venta</button>
          </div>
        </div>
      </div>
    </div>

    <div v-if="showClientModal" class="modal-overlay">
      <div class="modal-card">
        <div class="modal-header">
          <h3>Nuevo cliente</h3>
          <button class="close-btn" aria-label="Cerrar" @click="cerrarModalCliente">
            <X :size="18" />
          </button>
        </div>
        <div class="modal-body">
          <div class="form-group">
            <label>Nombre completo *</label>
            <input
              v-model="clientForm.name"
              type="text"
              maxlength="60"
              placeholder="Ej: Laura Ramírez"
              class="form-input"
              @input="sanitizarNombreCliente"
            />
          </div>

          <div class="form-group">
            <label>Cédula *</label>
            <input
              v-model="clientForm.documento"
              type="text"
              inputmode="numeric"
              maxlength="12"
              placeholder="Ej: 1090456789"
              class="form-input"
              @input="sanitizarSoloNumeros('documento', 12)"
            />
          </div>

          <div class="form-group">
            <label>Teléfono *</label>
            <input
              v-model="clientForm.phone"
              type="text"
              inputmode="numeric"
              maxlength="10"
              placeholder="Ej: 3001234567"
              class="form-input"
              @input="sanitizarSoloNumeros('phone', 10)"
            />
          </div>

          <p class="form-hint">Moto (opcional). Si registras una, completa marca, modelo y placa.</p>
          <div class="form-row">
            <div class="form-group grow">
              <label>Marca</label>
              <input v-model="clientForm.marca" type="text" maxlength="50" placeholder="Ej: Yamaha" class="form-input" />
            </div>
            <div class="form-group grow">
              <label>Modelo</label>
              <input v-model="clientForm.modelo" type="text" maxlength="50" placeholder="Ej: FZ 25" class="form-input" />
            </div>
          </div>

          <div class="form-group">
            <label>Placa</label>
            <input
              v-model="clientForm.placa"
              type="text"
              maxlength="10"
              placeholder="Ej: ABC12D"
              class="form-input"
              @input="sanitizarPlacaCliente"
            />
          </div>

          <p v-if="clientError" class="form-error" role="alert">{{ clientError }}</p>
          <div class="modal-actions">
            <button type="button" class="btn-cancel" @click="cerrarModalCliente">Cancelar</button>
            <button type="button" class="btn-save" @click="saveClient">Guardar cliente</button>
          </div>
        </div>
      </div>
    </div>

    <div v-if="showCitaModal" class="modal-overlay">
      <div class="modal-card">
        <div class="modal-header"><h3>Agendar cita</h3><button class="close-btn" aria-label="Cerrar" @click="showCitaModal = false"><X :size="18" /></button></div>
        <div class="modal-body">
          <div class="form-group">
            <label>Cliente</label>
            <select v-model="citaForm.clientId" class="form-input" @change="fillCitaFromClient">
              <option value="" disabled>Selecciona un cliente</option>
              <option v-for="c in clients" :key="c.id" :value="c.id">{{ c.name }}</option>
            </select>
          </div>
          <div class="form-group">
            <label>Fecha *</label>
            <input v-model="citaForm.date" type="date" class="form-input" />
          </div>
          <div class="form-group">
            <label>Hora *</label>
            <input v-model="citaForm.time24" type="time" class="form-input" />
          </div>
          <div v-if="motosClienteCita.length" class="form-group">
            <label>Moto registrada</label>
            <select v-model="citaMotoSel" class="form-input" @change="aplicarMotoSeleccionada">
              <option value="">Otra / escribir manualmente</option>
              <option v-for="m in motosClienteCita" :key="m.id" :value="m.id">{{ m.label }} · {{ m.placa }}</option>
            </select>
          </div>
          <div class="form-group"><label>Moto</label><input v-model="citaForm.moto" type="text" maxlength="60" placeholder="Ej: Pulsar NS 200" class="form-input" :readonly="!!citaForm.vehiculoId" /></div>
          <div class="form-group"><label>Placa</label><input v-model="citaForm.placa" type="text" maxlength="10" placeholder="Ej: ABC12D" class="form-input" :readonly="!!citaForm.vehiculoId" /></div>
          <p v-if="citaForm.vehiculoId" class="cita-hint">Vinculada al vehículo registrado seleccionado; para escribir otra moto, elige “Otra / escribir manualmente”.</p>
          <div class="form-group">
            <label>Observaciones</label>
            <textarea v-model="citaForm.observaciones" maxlength="300" rows="2" placeholder="Opcional: detalles o motivo de la cita" class="form-input"></textarea>
          </div>
          <p v-if="citaError" class="form-error">{{ citaError }}</p>
          <div class="modal-actions">
            <button type="button" class="btn-cancel" @click="showCitaModal = false">Cancelar</button>
            <button class="btn-save" :disabled="guardandoCita" @click="saveCita">Agendar cita</button>
          </div>
        </div>
      </div>
    </div>

    <NuevaOrdenModal
      v-if="showNuevaOrden"
      @close="showNuevaOrden = false"
      @created="onOrdenServicioCreada"
    />

    <div v-if="toastMessage" class="toast" role="status">{{ toastMessage }}</div>
  </AppShell>
</template>

<script setup>
import { stockLevel, stockLabel, stockColor, stockPct, formatCOP } from '../data/productos'
import { ref, reactive, computed, watch, onMounted, onUnmounted } from 'vue'
import {
  ShoppingBag, Package, Users, CalendarDays, Receipt, Wallet, PackageSearch, Search, List, LayoutGrid,
  PlusCircle, UserPlus, CalendarPlus, ShoppingCart, Plus, Minus, Trash2, X
} from 'lucide-vue-next'
import AppShell from '../components/AppShell.vue'
import MetricsMenu from '../components/MetricsMenu.vue'
import ProductCollection from '../components/ProductCollection.vue'
import ProductDetailModal from '../components/ProductDetailModal.vue'
import BigModal from '../components/BigModal.vue'
import {
  listarVentas,
  crearVenta,
  listarClientes,
  crearClienteVenta,
  listarPiezasVenta
} from '../services/ventasService'
import {
  listarCitas,
  crearCita,
  cambiarEstadoCita,
  ESTADOS_CITA
} from '../services/citasService'
import { listarMotosCliente, agregarMotoCliente, placaValida, enriquecerClientesConMotos } from '../services/clienteService'
import NuevaOrdenModal from '../components/NuevaOrdenModal.vue'
import { obtenerRolActual, normalizarRol } from '../utils/authRol'

defineProps({ isDarkMode: Boolean })
defineEmits(['change-view', 'toggle-theme'])

const navItems = [
  { key: 'ventas', label: 'Ventas', icon: ShoppingBag },
  { key: 'catalogo', label: 'Catálogo', icon: Package },
  { key: 'clientes', label: 'Clientes', icon: Users },
  { key: 'citas', label: 'Citas', icon: CalendarDays }
]
const activeTab = ref('ventas')
const tabs = {
  ventas: { title: 'Mis Ventas del Día', sub: 'Ventas de mostrador registradas por tu usuario', placeholder: 'Buscar venta o cliente...' },
  catalogo: { title: 'Catálogo de Repuestos', sub: 'Consulta precios y stock en tiempo real para venta inmediata', placeholder: 'Buscar repuesto...' },
  clientes: { title: 'Fichas de Clientes', sub: 'Consulta clientes y registra nuevos para la factura', placeholder: 'Buscar nombre, cédula o placa...' },
  citas: { title: 'Agenda de Citas y Recepción', sub: 'Control de ingresos de motocicletas a mantenimiento preventivo', placeholder: 'Buscar cliente, fecha o placa...' }
}
const tabInfo = computed(() => tabs[activeTab.value])
const search = reactive({ ventas: '', catalogo: '', clientes: '', citas: '' })
const views = reactive({ catalogo: 'cards', clientes: 'cards', citas: 'cards' })
const initials = (n) => (n || '').split(' ').filter(Boolean).slice(0, 2).map(w => w[0].toUpperCase()).join('') || '?'

const toastMessage = ref('')
let toastTimer = null
const showToast = (msg) => { toastMessage.value = msg; clearTimeout(toastTimer); toastTimer = setTimeout(() => { toastMessage.value = '' }, 2800) }
onUnmounted(() => clearTimeout(toastTimer))

// #69 (BUG-03): el Vendedor también puede registrar órdenes de servicio reales.
// El modal consulta por sí mismo los mecánicos activos; aquí ya no se precargan.
const showNuevaOrden = ref(false)
const onOrdenServicioCreada = ({ id, estado }) => {
  showNuevaOrden.value = false
  showToast(`Orden ${id ?? ''} creada (estado: ${estado || 'DIAGNOSTICO'}).`)
}

const todayISO = () => {
  const ahora = new Date()
  const y = ahora.getFullYear()
  const m = String(ahora.getMonth() + 1).padStart(2, '0')
  const d = String(ahora.getDate()).padStart(2, '0')
  return `${y}-${m}-${d}`
}
const fmtDate = (iso) => {
  if (!iso) return '—'
  const parsed = new Date(`${String(iso).slice(0, 10)}T00:00:00`)
  return Number.isNaN(parsed.getTime())
    ? String(iso)
    : parsed.toLocaleDateString('es-CO', { day: '2-digit', month: 'short', year: 'numeric' })
}
const formatHour = (t) => {
  if (!t || !t.includes(':')) return '—'
  const [h, m] = t.split(':').map(Number)
  return `${String(h % 12 === 0 ? 12 : h % 12).padStart(2, '0')}:${String(m).padStart(2, '0')} ${h >= 12 ? 'PM' : 'AM'}`
}

const products = ref([])
const clients = ref([])
const sales = ref([])
const cargandoVentas = ref(false)
const guardandoVenta = ref(false)
const guardandoCliente = ref(false)
const guardandoCita = ref(false)

const citas = ref([])
const citasError = ref('')

const cargarDatosMostrador = async () => {
  cargandoVentas.value = true
  try {
    const [piezasRes, clientesRes, ventasRes, citasRes] = await Promise.allSettled([
      listarPiezasVenta(),
      listarClientes(),
      listarVentas(),
      listarCitas()
    ])
    if (piezasRes.status === 'fulfilled') products.value = piezasRes.value
    if (clientesRes.status === 'fulfilled') {
      clients.value = clientesRes.value
      // Enriquecer con las motos reales (1:N) para no mostrar "Sin moto" si sí tienen.
      enriquecerClientesConMotos(clients.value)
        .then((conMotos) => { clients.value = conMotos })
        .catch(() => {})
    }
    if (ventasRes.status === 'fulfilled') sales.value = ventasRes.value
    if (citasRes.status === 'fulfilled') {
      citas.value = citasRes.value
      citasError.value = ''
    } else {
      citas.value = []
      citasError.value = citasRes.reason?.message || 'No se pudo cargar la agenda de citas.'
    }
  } finally {
    cargandoVentas.value = false
  }
}

onMounted(cargarDatosMostrador)

const selectedProduct = ref(null)
const filteredCatalog = computed(() => {
  const q = search.catalogo.trim().toLowerCase()
  const list = q ? products.value.filter(p => p.name.toLowerCase().includes(q) || p.code.toLowerCase().includes(q) || p.category.toLowerCase().includes(q)) : products.value
  return [...list].sort((a, b) => a.name.localeCompare(b.name))
})

const clientDisplay = (client) => {
  if (!client) return 'Consumidor Final'
  if (typeof client === 'string') return client.trim() || 'Consumidor Final'
  if (typeof client === 'object') {
    return (client.nombre || client.name || '').trim() || 'Consumidor Final'
  }
  return 'Consumidor Final'
}

const filteredClients = computed(() => {
  const q = (search.clientes || '').trim().toLowerCase()
  if (!q) return clients.value
  return clients.value.filter(c =>
    (c?.name || c?.nombre || '').toLowerCase().includes(q) ||
    String(c?.documento || '').includes(q) ||
    (c?.placa || '').toLowerCase().includes(q) ||
    (c?.moto || '').toLowerCase().includes(q)
  )
})

const clientSales = computed(() =>
  selectedClient.value
    ? sales.value
        .filter(s => clientDisplay(s?.client) === (selectedClient.value?.name || selectedClient.value?.nombre))
        .sort((a, b) => (b?.date || '').localeCompare(a?.date || ''))
    : []
)
const selectedClient = ref(null)
const motosCliente = ref([])
const cargandoMotos = ref(false)
const motoForm = ref({ marca: '', modelo: '', placa: '' })
const motoError = ref('')
const guardandoMoto = ref(false)
const cargarMotosCliente = async (id) => {
  motosCliente.value = []
  motoForm.value = { marca: '', modelo: '', placa: '' }
  motoError.value = ''
  if (id === null || id === undefined) return
  cargandoMotos.value = true
  try {
    motosCliente.value = await listarMotosCliente(id)
  } finally {
    cargandoMotos.value = false
  }
}
const agregarMotoACliente = async () => {
  if (guardandoMoto.value || !selectedClient.value) return
  const marca = (motoForm.value.marca || '').trim()
  const modelo = (motoForm.value.modelo || '').trim()
  const placa = (motoForm.value.placa || '').trim()
  if (!marca || !modelo || !placa) { motoError.value = 'Completa marca, modelo y placa.'; return }
  if (!placaValida(placa)) { motoError.value = 'Placa inválida (ej: ABC12D o ABC123).'; return }
  guardandoMoto.value = true
  motoError.value = ''
  try {
    const nueva = await agregarMotoCliente(selectedClient.value.id, { marca, modelo, placa })
    motosCliente.value.push(nueva)
    motoForm.value = { marca: '', modelo: '', placa: '' }
    selectedClient.value.moto = nueva.label
    selectedClient.value.placa = nueva.placa
    showToast('Moto registrada.')
  } catch (err) {
    motoError.value = err?.message || 'No se pudo registrar la moto.'
  } finally {
    guardandoMoto.value = false
  }
}
watch(selectedClient, (c) => { cargarMotosCliente(c?.id ?? null) })

const showClientModal = ref(false)
const clientError = ref('')
const clientForm = ref({ name: '', documento: '', phone: '', marca: '', modelo: '', placa: '' })
const openClientModal = () => {
  clientForm.value = { name: '', documento: '', phone: '', marca: '', modelo: '', placa: '' }
  clientError.value = ''
  showClientModal.value = true
}

const sanitizarNombreCliente = () => {
  clientForm.value.name = (clientForm.value.name || '')
    .replace(/[^a-zA-ZáéíóúÁÉÍÓÚñÑüÜ\s]/g, '')
    .replace(/\s{2,}/g, ' ')
}

const sanitizarSoloNumeros = (campo, maxLen) => {
  clientForm.value[campo] = (clientForm.value[campo] || '')
    .replace(/\D/g, '')
    .slice(0, maxLen)
}

const sanitizarPlacaCliente = () => {
  let limpio = (clientForm.value.placa || '')
    .toUpperCase()
    .replace(/[^A-Z0-9]/g, '')
    .slice(0, 6)

  if (limpio.length > 3) {
    limpio = `${limpio.slice(0, 3)}-${limpio.slice(3)}`
  }
  clientForm.value.placa = limpio
}

const cerrarModalCliente = () => {
  showClientModal.value = false
  clientError.value = ''
}

const validarFormularioCliente = () => {
  clientError.value = ''

  const nombre = (clientForm.value.name || '').trim()
  const documento = (clientForm.value.documento || '').trim()
  const telefono = (clientForm.value.phone || '').trim()
  const marca = (clientForm.value.marca || '').trim()
  const modelo = (clientForm.value.modelo || '').trim()
  const placa = (clientForm.value.placa || '').trim()

  if (!nombre) {
    clientError.value = 'El nombre completo es obligatorio.'
    return false
  }
  if (!/^[a-zA-ZáéíóúÁÉÍÓÚñÑüÜ\s]{3,60}$/.test(nombre)) {
    clientError.value = 'El nombre solo debe contener letras y mínimo 3 caracteres.'
    return false
  }

  if (!documento) {
    clientError.value = 'La cédula es obligatoria.'
    return false
  }
  if (!/^\d{6,12}$/.test(documento)) {
    clientError.value = 'La cédula debe tener entre 6 y 12 dígitos numéricos.'
    return false
  }

  if (!telefono) {
    clientError.value = 'El teléfono es obligatorio.'
    return false
  }
  if (!/^\d{7,10}$/.test(telefono)) {
    clientError.value = 'El teléfono debe tener entre 7 y 10 dígitos numéricos.'
    return false
  }

  const algunaMoto = marca || modelo || placa
  if (algunaMoto) {
    if (!marca || !modelo || !placa) {
      clientError.value = 'Para registrar la moto completa marca, modelo y placa (o déjalos vacíos).'
      return false
    }
    if (marca.length < 2 || modelo.length < 2) {
      clientError.value = 'Marca y modelo deben tener al menos 2 caracteres.'
      return false
    }
    if (!placaValida(placa)) {
      clientError.value = 'Placa inválida (ej: ABC12D o ABC123).'
      return false
    }
  }

  clientForm.value.name = nombre
  clientForm.value.documento = documento
  clientForm.value.phone = telefono
  clientForm.value.marca = marca
  clientForm.value.modelo = modelo
  clientForm.value.placa = placa
  return true
}

const saveClient = async () => {
  if (guardandoCliente.value) return
  if (!validarFormularioCliente()) return

  const f = clientForm.value
  const documento = f.documento.trim()
  if (clients.value.some((c) => String(c.documento || '').trim() === documento)) {
    clientError.value = 'Ya existe un cliente con esa cédula.'
    return
  }

  guardandoCliente.value = true
  clientError.value = ''
  try {
    const creado = await crearClienteVenta(f)
    const marca = (f.marca || '').trim()
    const modelo = (f.modelo || '').trim()
    const placa = (f.placa || '').trim()
    if (marca && modelo && placa && creado?.id != null) {
      try {
        const moto = await agregarMotoCliente(creado.id, { marca, modelo, placa })
        creado.moto = moto.label
        creado.placa = moto.placa
      } catch (motoErr) {
        showToast('Cliente creado, pero la moto no se registró: ' + (motoErr?.message || 'error'))
      }
    }
    clients.value.unshift(creado)
    showClientModal.value = false
    showToast('Cliente registrado.')
  } catch (err) {
    clientError.value = err?.message || 'No se pudo registrar el cliente.'
  } finally {
    guardandoCliente.value = false
  }
}

const sumSales = (list) =>
  Array.isArray(list) ? list.reduce((a, s) => a + (Number(s?.total) || 0), 0) : 0

const saleSummary = (s) => {
  const items = Array.isArray(s?.items) ? s.items : []
  if (!items.length) return 'Sin repuestos'
  return items.map(i => `${i?.qty ?? 1}× ${i?.name || i?.nombre || 'Repuesto'}`).join(', ')
}

const todaySales = computed(() => sales.value.filter(s => s?.date === todayISO()))

const filteredSales = computed(() => {
  const q = (search.ventas || '').trim().toLowerCase()
  const list = [...todaySales.value].reverse()
  if (!q) return list
  return list.filter(s => {
    const cli = clientDisplay(s?.client).toLowerCase()
    const code = (s?.code || '').toLowerCase()
    const items = Array.isArray(s?.items) ? s.items : []
    return cli.includes(q) || code.includes(q) || items.some(i => (i?.name || i?.nombre || '').toLowerCase().includes(q))
  })
})

const periods = [{ value: 'dia', label: 'Día' }, { value: 'mes', label: 'Mes' }, { value: 'anio', label: 'Año' }]
const salesPeriod = ref('dia')
const totalGroup = ref('dia')
const inPeriod = (s, p) => {
  const t = todayISO()
  return p === 'dia' ? s.date === t : p === 'mes' ? s.date.slice(0, 7) === t.slice(0, 7) : s.date.slice(0, 4) === t.slice(0, 4)
}
const periodSales = computed(() => sales.value.filter(s => inPeriod(s, salesPeriod.value)).sort((a, b) => b.date.localeCompare(a.date) || b.time.localeCompare(a.time)))

const groupedTotals = computed(() => {
  const len = totalGroup.value === 'dia' ? 10 : totalGroup.value === 'mes' ? 7 : 4
  const map = {}
  sales.value.forEach(s => {
    const key = s.date.slice(0, len)
    map[key] = map[key] || { key, total: 0, count: 0 }
    map[key].total += s.total
    map[key].count += 1
  })
  const list = Object.values(map).sort((a, b) => b.key.localeCompare(a.key))
  const max = Math.max(1, ...list.map(g => g.total))
  return list.map(g => ({
    ...g,
    pct: Math.round((g.total / max) * 100),
    label: totalGroup.value === 'dia' ? fmtDate(g.key)
      : totalGroup.value === 'mes' ? new Date(g.key + '-01T00:00:00').toLocaleDateString('es-CO', { month: 'long', year: 'numeric' })
      : g.key
  }))
})

const infoAvail = ref('all')
const infoSort = ref('stock-asc')
const infoList = computed(() => {
  const list = products.value.filter(p => infoAvail.value === 'all' || stockLevel(p.stock) === infoAvail.value)
  const sorters = { 'stock-asc': (a, b) => a.stock - b.stock, 'stock-desc': (a, b) => b.stock - a.stock, 'sold-desc': (a, b) => b.sold - a.sold, 'sold-asc': (a, b) => a.sold - b.sold }
  return [...list].sort(sorters[infoSort.value])
})

const menuItems = computed(() => [
  { key: 'ventas', label: 'Ventas', value: `${todaySales.value.length} hoy`, icon: Receipt, tone: 'green' },
  { key: 'total', label: 'Total vendido', value: `$ ${formatCOP(sumSales(todaySales.value))} hoy`, icon: Wallet, tone: 'orange' },
  { key: 'info', label: 'Info repuestos', value: `${products.value.length} referencias`, icon: PackageSearch, tone: 'yellow' }
])

const requiereFacturaCliente = ref(false)
const clientSearch = ref('')
const filteredSaleClients = computed(() => {
  const q = (clientSearch.value || '').trim().toLowerCase()
  if (!q) return clients.value
  return clients.value.filter(c =>
    (c?.name || c?.nombre || '').toLowerCase().includes(q) ||
    String(c?.documento || '').includes(q) ||
    (c?.placa || '').toLowerCase().includes(q)
  )
})
const showSaleModal = ref(false)
const saleError = ref('')
const saleForm = ref({ clientId: '', productCode: '', qty: 1 })
const cartLines = ref([])
const cartTotal = computed(() => cartLines.value.reduce((a, l) => a + l.qty * l.price, 0))
const stockOf = (code) => (products.value.find(p => p.code === code) || { stock: 0 }).stock
const inCartQty = (code) =>
  (cartLines.value.find(l => l.code === code) || { qty: 0 }).qty

const remainingStock = (code) =>
  Math.max(0, stockOf(code) - inCartQty(code))

const openSaleModal = (productCode = null, clientId = '') => {
  requiereFacturaCliente.value = Boolean(clientId)
  clientSearch.value = ''
  saleForm.value = { clientId, productCode: productCode || '', qty: 1 }
  cartLines.value = []
  saleError.value = ''
  if (productCode) addLine()
  showSaleModal.value = true
}
watch(requiereFacturaCliente, (checked) => {
  if (!checked) {
    clientSearch.value = ''
    saleForm.value.clientId = ''
  }
  saleError.value = ''
})
const sellFromDetail = (code) => { selectedProduct.value = null; openSaleModal(code) }
const sellToClient = (id) => { selectedClient.value = null; openSaleModal(null, id) }
const canAddSelectedLine = computed(() => {
  const code = saleForm.value.productCode
  const qty = Number(saleForm.value.qty)
  return Boolean(code) && qty >= 1 && qty <= remainingStock(code)
})
const addLine = () => {
  saleError.value = ''
  const product = products.value.find(p => p.code === saleForm.value.productCode)
  const qty = Number(saleForm.value.qty)
  if (!product) { saleError.value = 'Selecciona un repuesto.'; return }
  if (!qty || qty < 1) { saleError.value = 'La cantidad debe ser al menos 1.'; return }
  const existing = cartLines.value.find(l => l.code === product.code)
  if ((existing ? existing.qty : 0) + qty > product.stock) {
    saleError.value = `Solo hay ${product.stock} u. disponibles de "${product.name}".`
    return
  }
  if (existing) existing.qty += qty
  else cartLines.value.push({ id: product.id, code: product.code, name: product.name, price: product.price, qty })
  saleForm.value.productCode = ''
  saleForm.value.qty = 1
}
const removeLine = (line) => { cartLines.value = cartLines.value.filter(l => l.code !== line.code) }
const changeQty = (line, delta) => {
  saleError.value = ''
  const next = line.qty + delta
  if (next < 1) { removeLine(line); return }
  if (next > stockOf(line.code)) { saleError.value = `Solo hay ${stockOf(line.code)} u. disponibles de "${line.name}".`; return }
  line.qty = next
}
const confirmSale = async () => {
  if (guardandoVenta.value) return
  if (requiereFacturaCliente.value && !saleForm.value.clientId) {
    saleError.value = 'Selecciona un cliente registrado o desmarca la factura a cliente registrado.'
    return
  }
  if (!cartLines.value.length) {
    saleError.value = 'Agrega al menos un repuesto a la venta.'
    return
  }
  for (const l of cartLines.value) {
    if (l.qty > stockOf(l.code)) {
      saleError.value = `El stock de "${l.name}" cambió. Ajusta la cantidad.`
      return
    }
  }

  guardandoVenta.value = true
  saleError.value = ''

  try {
    const clienteId = requiereFacturaCliente.value ? saleForm.value.clientId : null
    const ventaCreada = await crearVenta({
      clienteId,
      metodoPago: 'EFECTIVO',
      items: cartLines.value
    })

    const ventaLista = {
      ...ventaCreada,
      date: ventaCreada?.date || todayISO(),
      time: ventaCreada?.time || new Date().toTimeString().slice(0, 5),
      items:
        Array.isArray(ventaCreada?.items) && ventaCreada.items.length
          ? ventaCreada.items
          : cartLines.value.map((l) => ({ ...l })),
      total:
        Number(ventaCreada?.total) > 0 ? Number(ventaCreada.total) : cartTotal.value
    }

    const [ventasActualizadas, piezasActualizadas] = await Promise.all([
      listarVentas().catch(() => null),
      listarPiezasVenta().catch(() => null)
    ])

    if (Array.isArray(ventasActualizadas)) {
      const yaEsta = ventasActualizadas.some((v) => String(v.id) === String(ventaLista.id))
      sales.value = yaEsta ? ventasActualizadas : [...ventasActualizadas, ventaLista]
    } else {
      sales.value = [...sales.value, ventaLista]
    }

    if (Array.isArray(piezasActualizadas)) {
      products.value = piezasActualizadas
    }

    showSaleModal.value = false
    activeTab.value = 'ventas'
    showToast('Venta registrada y stock actualizado.')
  } catch (err) {
    saleError.value = err?.message || 'No se pudo registrar la venta.'
  } finally {
    guardandoVenta.value = false
  }
}

const filteredCitas = computed(() => {
  const q = search.citas.trim().toLowerCase()
  const list = [...citas.value].sort((a, b) =>
    `${a.date || ''} ${a.time24 || ''}`.localeCompare(`${b.date || ''} ${b.time24 || ''}`)
  )
  return q
    ? list.filter(
        c =>
          String(c.cliente || '').toLowerCase().includes(q) ||
          String(c.placa || '').toLowerCase().includes(q) ||
          String(c.date || '').toLowerCase().includes(q)
      )
    : list
})
const selectedCita = ref(null)
const citaClientPhone = (c) => (clients.value.find(x => (x.name || x.nombre) === c.cliente) || {}).phone || '—'

const showCitaModal = ref(false)
const citaError = ref('')
const citaForm = ref({ clientId: '', date: todayISO(), time24: '09:00', moto: '', placa: '', vehiculoId: null, observaciones: '' })
const motosClienteCita = ref([])
const citaMotoSel = ref('')
const openCitaModal = () => {
  citaForm.value = { clientId: '', date: todayISO(), time24: '09:00', moto: '', placa: '', vehiculoId: null, observaciones: '' }
  motosClienteCita.value = []
  citaMotoSel.value = ''
  citaError.value = ''
  showCitaModal.value = true
}
const aplicarMotoSeleccionada = () => {
  const m = motosClienteCita.value.find(x => String(x.id) === String(citaMotoSel.value))
  if (m) {
    // Moto registrada: se fija el vehiculoId y se copian moto y placa del vehículo,
    // de modo que la descripción y la placa correspondan al vehículo seleccionado.
    const vid = Number(m.raw?.id ?? m.id)
    citaForm.value.vehiculoId = Number.isInteger(vid) ? vid : null
    citaForm.value.moto = m.label
    citaForm.value.placa = m.placa
  } else {
    // "Otra / escribir manualmente": sin vehículo registrado vinculado.
    citaForm.value.vehiculoId = null
  }
}
const fillCitaFromClient = async () => {
  citaMotoSel.value = ''
  motosClienteCita.value = []
  citaForm.value.vehiculoId = null
  const c = clients.value.find(x => String(x.id) === String(citaForm.value.clientId))
  if (!c) return
  citaForm.value.moto = c.moto || ''
  citaForm.value.placa = c.placa || ''
  const motos = await listarMotosCliente(c.id)
  motosClienteCita.value = motos
  if (motos.length) {
    citaMotoSel.value = motos[0].id
    aplicarMotoSeleccionada()
  }
}

// --- Estados de la cita (EstadoCita del backend, PR #65) ---
const CITA_ESTADO_LABEL = {
  PROGRAMADA: 'Programada', CONFIRMADA: 'Confirmada', EN_ATENCION: 'En atención',
  COMPLETADA: 'Completada', CANCELADA: 'Cancelada'
}
const CITA_ESTADO_CLASS = {
  PROGRAMADA: 'cita-st-prog', CONFIRMADA: 'cita-st-conf', EN_ATENCION: 'cita-st-aten',
  COMPLETADA: 'cita-st-comp', CANCELADA: 'cita-st-canc'
}
const citaEstado = (c) => (ESTADOS_CITA.includes(c?.estado) ? c.estado : 'PROGRAMADA')
const citaEstadoLabel = (c) => CITA_ESTADO_LABEL[citaEstado(c)]
const citaEstadoClass = (c) => CITA_ESTADO_CLASS[citaEstado(c)]

// Transiciones ofrecidas en la UI por rol y estado, según el mapa verificado en
// CitaService.java del backend. El backend revalida la regla real y los permisos.
// COMPLETADA y CANCELADA son estados finales (sin transiciones). GERENTE: solo lectura.
const CITA_TRANS_LABEL = {
  CONFIRMADA: 'Confirmar',
  EN_ATENCION: 'Iniciar atención',
  COMPLETADA: 'Completar',
  CANCELADA: 'Cancelar'
}
const CITA_TRANS_ADMIN_VENDEDOR = {
  PROGRAMADA: ['CONFIRMADA', 'EN_ATENCION', 'CANCELADA'],
  CONFIRMADA: ['EN_ATENCION', 'CANCELADA'],
  EN_ATENCION: ['COMPLETADA', 'CANCELADA']
}
const CITA_TRANSICIONES_POR_ROL = {
  ADMINISTRADOR: CITA_TRANS_ADMIN_VENDEDOR,
  VENDEDOR: CITA_TRANS_ADMIN_VENDEDOR,
  MECANICO: {
    PROGRAMADA: ['EN_ATENCION'],
    CONFIRMADA: ['EN_ATENCION'],
    EN_ATENCION: ['COMPLETADA']
  }
}
const rolCitaActual = normalizarRol(obtenerRolActual())
const transicionesCita = (c) => {
  const mapa = CITA_TRANSICIONES_POR_ROL[rolCitaActual]
  if (!mapa) return []
  return (mapa[citaEstado(c)] || []).map((estado) => ({ estado, label: CITA_TRANS_LABEL[estado] }))
}
const cambiandoEstadoCita = ref(false)
const citaDetalleError = ref('')
watch(selectedCita, () => { citaDetalleError.value = '' })
const cambiarEstadoDeCita = async (c, estado) => {
  if (!c || cambiandoEstadoCita.value) return
  cambiandoEstadoCita.value = true
  citaDetalleError.value = ''
  try {
    const actualizada = await cambiarEstadoCita(c.id, estado)
    const idx = citas.value.findIndex(x => String(x.id) === String(c.id))
    if (idx >= 0) citas.value[idx] = { ...citas.value[idx], ...actualizada }
    if (selectedCita.value && String(selectedCita.value.id) === String(c.id)) {
      selectedCita.value = { ...selectedCita.value, ...actualizada }
    }
    showToast(`Cita: ${CITA_ESTADO_LABEL[actualizada.estado] || 'estado actualizado'}.`)
  } catch (err) {
    citaDetalleError.value = err?.message || 'No se pudo actualizar el estado de la cita.'
  } finally {
    cambiandoEstadoCita.value = false
  }
}
const saveCita = async () => {
  if (guardandoCita.value) return
  const f = citaForm.value
  const client = clients.value.find(c => String(c.id) === String(f.clientId))
  if (!client) { citaError.value = 'Selecciona un cliente.'; return }
  if (!f.date) { citaError.value = 'Indica la fecha de la cita.'; return }
  if (!f.time24) { citaError.value = 'Indica la hora de la cita.'; return }
  // Moto y placa solo son obligatorias en registro manual; con una moto registrada
  // el backend las resuelve desde vehiculoId.
  if (!f.vehiculoId) {
    if (!f.moto.trim() || !f.placa.trim()) { citaError.value = 'Ingresa la moto y la placa.'; return }
    if (!placaValida(f.placa)) { citaError.value = 'Placa inválida (ej: ABC12D o ABC123).'; return }
  }

  guardandoCita.value = true
  citaError.value = ''
  try {
    const creada = await crearCita({
      clientId: client.id,
      vehiculoId: f.vehiculoId,
      date: f.date,
      time24: f.time24,
      cliente: client.name || client.nombre,
      moto: f.moto.trim(),
      placa: f.placa.trim().toUpperCase(),
      observaciones: f.observaciones.trim()
    })
    citas.value.push(creada)
    showCitaModal.value = false
    showToast('Cita agendada.')
  } catch (err) {
    citaError.value = err?.message || 'No se pudo agendar la cita.'
  } finally {
    guardandoCita.value = false
  }
}
</script>

<style scoped>
.card {
  background-color: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: 16px;
  padding: 24px;
}

.main-card {
  display: flex;
  flex-direction: column;
  gap: 22px;
}

.main-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 14px;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 14px;
}

.header-titles h3 {
  font-size: 17px;
  font-weight: 600;
  margin: 0 0 4px;
  color: var(--text-primary);
}

.header-titles p {
  font-size: 12px;
  color: var(--text-secondary);
  margin: 0;
}

.controls {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.search-box {
  position: relative;
  display: flex;
  align-items: center;
}

.search-ico {
  position: absolute;
  left: 12px;
  color: var(--text-secondary);
  pointer-events: none;
}

.search-input {
  background: var(--input-bg);
  border: 1px solid var(--border-color);
  border-radius: 10px;
  padding: 8px 14px 8px 36px;
  color: var(--text-primary);
  font-size: 12px;
  outline: none;
  width: 230px;
  height: 40px;
  box-sizing: border-box;
}

.search-input:focus {
  border-color: #E67E22;
}

.view-toggle {
  display: flex;
  background: var(--input-bg);
  border: 1px solid var(--border-color);
  padding: 4px;
  border-radius: 10px;
  gap: 4px;
  height: 40px;
  box-sizing: border-box;
  align-items: center;
}

.toggle-btn {
  background: transparent;
  border: none;
  color: var(--text-secondary);
  padding: 6px 12px;
  border-radius: 6px;
  font-size: 12px;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 6px;
  transition: all 0.2s;
}

.toggle-btn:hover {
  color: #E67E22;
}

.toggle-btn.active {
  background-color: #E67E22;
  color: #FFFFFF;
  font-weight: 600;
}

.btn-primary {
  background-color: #E67E22;
  color: #FFFFFF;
  border: none;
  border-radius: 10px;
  padding: 8px 16px;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  display: flex;
  align-items: center;
  gap: 8px;
  height: 40px;
  transition: background-color 0.2s;
}

.btn-primary:hover:not(:disabled) {
  background-color: #D35400;
}

.btn-primary:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.btn-primary.big {
  height: 46px;
  padding: 0 22px;
  font-size: 14px;
}

.empty {
  font-size: 13px;
  color: var(--text-secondary);
  margin: 0;
}

/* Error de consulta / respuesta incompatible: se distingue de una agenda vacía. */
.cita-error {
  color: #dc2626;
  font-weight: 600;
  border: 1px solid rgba(220, 38, 38, 0.35);
  border-radius: 10px;
  padding: 10px 14px;
  background: rgba(220, 38, 38, 0.08);
}

.big-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.big-row {
  display: flex;
  align-items: center;
  gap: 20px;
  background: var(--input-bg);
  border: 1px solid var(--border-color);
  border-radius: 16px;
  padding: 20px 24px;
  transition: transform 0.2s, border-color 0.2s;
}

.big-row.clickable,
.big-card.clickable {
  cursor: pointer;
}

.big-row.clickable:hover {
  transform: translateX(4px);
  border-color: #E67E22;
}

.big-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.big-main h4 {
  margin: 0;
  font-size: 19px;
  font-weight: 700;
  color: var(--text-primary);
}

.big-code {
  font-size: 12px;
  font-weight: 700;
  color: var(--text-secondary);
}

.big-sub {
  font-size: 14px;
  color: var(--text-secondary);
}

.big-end {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 6px;
  flex-shrink: 0;
  color: var(--text-primary);
}

.big-end strong {
  font-size: 15px;
}

.money {
  font-size: 21px !important;
  color: #2ECC71;
}

.method-badge,
.status-pill {
  font-size: 11px;
  font-weight: 700;
  padding: 4px 10px;
  border-radius: 6px;
  background: rgba(46, 204, 113, 0.15);
  color: #2ECC71;
}

.status-pill.right {
  align-self: flex-end;
}

/* Estados de cita (PR #65) */
.status-pill.cita-st-prog { background: rgba(52, 152, 219, 0.15); color: #3498DB; }
.status-pill.cita-st-conf { background: rgba(155, 89, 182, 0.15); color: #9B59B6; }
.status-pill.cita-st-aten { background: rgba(241, 196, 15, 0.18); color: #B7950B; }
.status-pill.cita-st-comp { background: rgba(46, 204, 113, 0.15); color: #2ECC71; }
.status-pill.cita-st-canc { background: rgba(231, 76, 60, 0.15); color: #E74C3C; }
.cita-st-prog { color: #3498DB; }
.cita-st-conf { color: #9B59B6; }
.cita-st-aten { color: #B7950B; }
.cita-st-comp { color: #2ECC71; }
.cita-st-canc { color: #E74C3C; }
.cita-acciones { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 12px; }
.cita-hint { font-size: 12px; color: var(--text-secondary); margin: -4px 0 4px; }

.plate {
  color: #E67E22;
  font-size: 16px;
}

.big-avatar {
  width: 56px;
  height: 56px;
  border-radius: 14px;
  background: rgba(230, 126, 34, 0.15);
  color: #E67E22;
  font-weight: 800;
  font-size: 20px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.big-avatar.lg {
  width: 76px;
  height: 76px;
  font-size: 26px;
  border-radius: 18px;
}

.big-avatar.xl {
  width: 92px;
  height: 92px;
  font-size: 32px;
  border-radius: 22px;
}

.big-time {
  min-width: 110px;
  font-size: 20px;
  font-weight: 800;
  color: #E67E22;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.cita-date-sub {
  font-size: 11px;
  font-weight: 600;
  color: var(--text-secondary);
}

.big-time-lg {
  font-size: 26px;
  font-weight: 800;
  color: #E67E22;
}

.big-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: 22px;
}

.big-card {
  background: var(--input-bg);
  border: 1px solid var(--border-color);
  border-radius: 20px;
  padding: 26px;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
  transition: transform 0.2s, box-shadow 0.2s, border-color 0.2s;
}

.big-card:hover {
  transform: translateY(-4px);
  box-shadow: 0 12px 26px rgba(0, 0, 0, 0.2);
  border-color: #E67E22;
}

.big-card h4 {
  margin: 6px 0 0;
  font-size: 21px;
  font-weight: 700;
  color: var(--text-primary);
}

.big-chip {
  margin-top: 6px;
  font-size: 13px;
  font-weight: 600;
  padding: 6px 12px;
  border-radius: 8px;
  background: rgba(230, 126, 34, 0.12);
  color: #E67E22;
}

.detail-top {
  display: flex;
  align-items: center;
  gap: 22px;
  flex-wrap: wrap;
}

.detail-grid {
  flex: 1;
  display: grid;
  grid-template-columns: repeat(2, minmax(150px, 1fr));
  gap: 14px;
}

.detail-grid.single {
  grid-template-columns: 1fr 1fr;
}

.detail-grid div {
  background: var(--input-bg);
  border: 1px solid var(--border-color);
  border-radius: 12px;
  padding: 14px 16px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.detail-grid span {
  font-size: 11px;
  font-weight: 700;
  color: var(--text-secondary);
  text-transform: uppercase;
  letter-spacing: 0.4px;
}

.detail-grid strong {
  font-size: 16px;
  color: var(--text-primary);
}

.modal-overlay {
  position: fixed;
  inset: 0;
  background: rgba(0, 0, 0, 0.6);
  backdrop-filter: blur(4px);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 100;
  padding: 16px;
}

.modal-actions {
  display: flex;
  gap: 10px;
  margin-top: 4px;
}

.modal-actions .btn-save {
  flex: 1;
  margin: 0;
}

.btn-cancel {
  padding: 11px 16px;
  border-radius: 10px;
  border: 1px solid var(--border-color);
  background: transparent;
  color: var(--text-secondary);
  font-weight: 600;
  cursor: pointer;
}

.btn-cancel:hover {
  color: var(--text-primary);
  background: var(--input-bg);
}

.big-card h4,
.big-card .big-sub,
.big-card .big-chip,
.big-card .plate,
.big-main,
.big-main h4,
.big-main .big-sub,
.big-row .plate {
  overflow-wrap: anywhere;
  word-break: break-word;
  min-width: 0;
}

.form-row { display: flex; gap: 10px; }
.form-hint { font-size: 12px; color: var(--text-secondary); margin: 2px 0 0; }
.moto-add { display: grid; grid-template-columns: 1fr 1fr 1fr auto; gap: 8px; align-items: center; margin-top: 8px; }
.moto-add .btn-save { margin: 0; white-space: nowrap; }
.card-moto-btn { display: inline-flex; align-items: center; gap: 4px; margin-top: 6px; padding: 6px 12px; border-radius: 8px; border: 1px solid var(--border-color); background: transparent; color: var(--text-secondary); font-size: 12px; font-weight: 600; cursor: pointer; }
.card-moto-btn:hover { color: var(--text-primary); background: var(--input-bg); border-color: var(--accent-primary); }
.big-row .card-moto-btn { margin-top: 0; }

.modal-card {
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  border-radius: 16px;
  width: 440px;
  max-width: 100%;
  max-height: 90vh;
  overflow-y: auto;
  padding: 24px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.modal-card.modal-wide {
  width: 580px;
}

.modal-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  border-bottom: 1px solid var(--border-color);
  padding-bottom: 12px;
}

.modal-header h3 {
  font-size: 16px;
  margin: 0;
  font-weight: 600;
  color: var(--text-primary);
}

.close-btn {
  background: transparent;
  border: none;
  color: var(--text-secondary);
  cursor: pointer;
  display: flex;
}

.close-btn:hover {
  color: var(--text-primary);
}

.modal-body {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.form-group {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.form-group.grow {
  flex: 1;
  min-width: 0;
}

.form-group label {
  font-size: 11px;
  font-weight: 700;
  color: var(--text-secondary);
}

.form-input {
  background: var(--input-bg);
  border: 1px solid var(--border-color);
  border-radius: 8px;
  padding: 8px 12px;
  color: var(--text-primary);
  font-size: 13px;
  outline: none;
  width: 100%;
  box-sizing: border-box;
}

.form-input:focus {
  border-color: #E67E22;
}

.form-error {
  font-size: 12px;
  color: #E74C3C;
  margin: 0;
}

.btn-save {
  background: #E67E22;
  color: #FFF;
  border: none;
  border-radius: 8px;
  padding: 10px 16px;
  font-weight: 600;
  cursor: pointer;
  transition: background-color 0.2s, opacity 0.2s;
}

.btn-save:hover:not(:disabled) {
  background: #D35400;
}

.btn-save:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.add-line-row {
  display: flex;
  align-items: flex-end;
  gap: 10px;
}

.qty-group {
  width: 80px;
}

.btn-add-line {
  background: #E67E22;
  color: #FFF;
  border: none;
  border-radius: 8px;
  width: 38px;
  height: 36px;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.btn-add-line:hover {
  background: #D35400;
}

.cart-box {
  background: var(--input-bg);
  border: 1px solid var(--border-color);
  border-radius: 12px;
  padding: 10px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 52px;
}

.cart-empty {
  font-size: 12px;
  color: var(--text-secondary);
  margin: 0;
  padding: 6px 4px;
}

.cart-line {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 6px 4px;
  border-bottom: 1px solid var(--border-color);
}

.cart-line:last-child {
  border-bottom: none;
}

.cart-line-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.cart-line-info strong {
  font-size: 13px;
  color: var(--text-primary);
}

.cart-line-info span {
  font-size: 11px;
  color: var(--text-secondary);
}

.cart-qty {
  display: flex;
  align-items: center;
  gap: 8px;
}

.cart-qty span {
  font-size: 13px;
  font-weight: 700;
  min-width: 18px;
  text-align: center;
  color: var(--text-primary);
}

.cart-qty button {
  background: var(--bg-card);
  border: 1px solid var(--border-color);
  color: var(--text-primary);
  width: 24px;
  height: 24px;
  border-radius: 6px;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
}

.cart-qty button:hover {
  border-color: #E67E22;
  color: #E67E22;
}

.cart-line-total {
  font-size: 13px;
  font-weight: 700;
  color: #2ECC71;
  min-width: 84px;
  text-align: right;
}

.cart-remove {
  background: transparent;
  border: none;
  color: var(--text-secondary);
  cursor: pointer;
  display: flex;
  padding: 4px;
  border-radius: 6px;
}

.cart-remove:hover {
  color: #E74C3C;
  background: rgba(231, 76, 60, 0.1);
}

.cart-total-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  font-size: 14px;
  border-top: 1px solid var(--border-color);
  padding-top: 12px;
  color: var(--text-primary);
}

.cart-total-row strong {
  font-size: 20px;
  color: #2ECC71;
}

.toast {
  position: fixed;
  bottom: 24px;
  right: 24px;
  background: var(--bg-card);
  color: var(--text-primary);
  border: 1px solid #E67E22;
  border-left-width: 4px;
  border-radius: 10px;
  padding: 12px 16px;
  font-size: 13px;
  font-weight: 600;
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.3);
  z-index: 200;
}

@media (max-width: 768px) {
  .big-row {
    flex-wrap: wrap;
  }

  .big-end {
    align-items: flex-start;
  }
}
</style>