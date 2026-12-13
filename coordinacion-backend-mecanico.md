# Nota de coordinación — Backend 1 · Integración del mecánico (PR #63)

**De:** Frontend (soul-motors-web)
**Contexto:** El PR #63 conecta el panel del mecánico con el backend (cronómetro, checklist/garantía y creación de órdenes). Dos puntos de la revisión **no se pueden resolver desde el frontend** porque dependen del contrato/lógica del backend. Se solicita coordinación.

---

## P1.4 — El contrato de creación de orden no acepta prioridad ni kilometraje de ingreso

**Situación.** El formulario "Añadir reparación" del mecánico capta **prioridad** y **kilometraje de ingreso**, pero `POST /ordenes` (`CrearOrdenRequest`) no tiene campos para ellos, así que esos datos **no se persisten**.

**Contrato actual** (`orden/CrearOrdenRequest.java`):
```
vehiculoId           Long      @NotNull
mecanicoAsignadoId   Long      @NotNull
vendedorId           Long
ordenPadreGarantiaId Long
descripcionIngreso   String    @NotBlank
costoManoObra        BigDecimal @PositiveOrZero
```

**Petición al backend:**
1. Añadir al `CrearOrdenRequest` (y persistir en `OrdenTrabajo`):
   - `prioridad` — enum/String `ALTA | MEDIA | BAJA` (opcional, con default `MEDIA` si se omite).
   - `kilometrajeIngreso` — `Integer`, `@PositiveOrZero` (opcional o `@NotNull`, según se defina).
2. Exponer ambos en `OrdenTecnicoDto` (`prioridad`, `kilometrajeIngreso`). *El frontend ya los lee de ese DTO al mapear.*

**Estado del frontend:** listo. En cuanto el contrato acepte los campos, `ordenesService.crearOrdenTecnico` los enviará (ya se validan en el formulario). No requiere más trabajo de frontend salvo conectar los dos campos al payload.

---

## P1.5 — Detención y persistencia del cronómetro al FINALIZAR

**Situación.** Al pasar una orden a `FINALIZADA`, el frontend ya aplica una **mitigación**: antes de llamar a `/avanzar`, si el cronómetro sigue activo lo detiene con `PATCH /ordenes/{id}/cronometro` (`PAUSAR`) para no perder el tiempo trabajado. Pero esto depende de **dos llamadas encadenadas** desde el cliente; si la orden se finaliza por otra vía (p. ej. acciones de administrador, o un flujo que no pase por el panel del mecánico), el cronómetro podría quedar **activo** y el tiempo sin acumular.

**Petición al backend:**
1. Que al transicionar una orden a `FINALIZADA` (idealmente también a `ENTREGADA`/`CANCELADA`), el backend **detenga el cronómetro si está activo** y acumule el tiempo en `tiempoTrabajadoMin` de forma **atómica dentro de `/avanzar`** (y `/cancelar`). Así la persistencia no depende del cliente.
2. Confirmar que, tras `/avanzar`, `OrdenTecnicoDto` devuelve el estado actualizado del cronómetro (`cronometroActivo`, `cronometroInicioAt`, `tiempoTrabajadoMin`). *El frontend usa esos campos para reconstruir el cronómetro al recargar.*

**Estado del frontend:** la mitigación queda en el PR #63; si el backend asume la detención atómica, la llamada extra del cliente pasa a ser redundante (no estorba) y puede retirarse después.

---

## Otros pendientes de Backend 1 (del último review)

- **Precisión del cronómetro:** evitar la pérdida de segundos causada por `Duration.toMinutes()` en cada pausa. Acumular en segundos (o redondear de forma consistente) para que varias pausas no descarten fracciones de minuto.
- **Un único cronómetro activo por mecánico:** garantizar que solo haya un cronómetro activo por mecánico, independientemente de pestañas o dispositivos (al iniciar uno, pausar en servidor cualquier otro activo del mismo mecánico). Hoy el frontend lo intenta desde el cliente, pero no puede cubrir sesiones/pestañas paralelas.
- **Recertificación de garantías:** controlar la recertificación; actualmente un segundo `POST /garantia` puede restablecer el estado a `VIGENTE` y modificar el vencimiento. El frontend ya bloquea el reintento en UI, pero el backend debería rechazarlo o versionarlo.
- **Autoría de órdenes:** verificar que un mecánico únicamente pueda crear órdenes asignadas a sí mismo (`mecanicoAsignadoId == usuario autenticado`).

## Integración conjunta (frontend + backend)

- **Persistencia parcial del checklist:** permitir guardar el checklist técnico sin certificar inmediatamente la garantía (hoy `POST /garantia` exige los 5 `chk` + km). Se necesita un endpoint/variante que persista los `chk` de forma incremental.
- **Zonas horarias del cronómetro:** unificar el tratamiento. El backend expone `cronometroInicioAt` como `LocalDateTime` (sin zona) y el frontend lo interpreta como hora local; acordar UTC/ISO con zona para que el tiempo transcurrido sea exacto entre cliente y servidor.
- **Payload de creación:** el frontend actualizará `crearOrdenTecnico` para enviar `prioridad` y `kilometrajeIngreso` en cuanto el nuevo contrato (P1.4) esté disponible.

---

## Verificación conjunta sugerida (tras el despliegue)
Comportamiento a validar una vez aplicados los cambios de backend:
- **Recargar la página** con un cronómetro activo y con checklist certificado → se reconstruyen correctamente.
- **Cerrar sesión y volver a iniciar** → el estado proviene del backend, sin datos locales.
- **Fallos de comunicación** → la UI no deja el cronómetro en estado falso ni inventa datos.
- **Finalizar una orden** con el cronómetro corriendo → el tiempo queda persistido y el cronómetro detenido.

---

## Resumen de endpoints usados por el frontend del mecánico (referencia)
| Acción | Endpoint | Estado |
|--------|----------|--------|
| Listar mis órdenes | `GET /ordenes/mis-ordenes` | OK |
| Avanzar estado | `PATCH /ordenes/{id}/avanzar` | OK |
| Cronómetro | `PATCH /ordenes/{id}/cronometro` (`INICIAR`/`PAUSAR`) | OK |
| Checklist + garantía | `POST` / `GET /ordenes/{id}/garantia` | OK |
| Crear orden | `POST /ordenes` | **requiere P1.4** |
| Buscar vehículo | `GET /motos?placa=` | OK |
