-- ==========================================
-- SCRIPT DDL Y SEED v2.2 - SOUL MOTORS
-- Entorno: Neon (PostgreSQL 17 Cloud)
-- ==========================================

-- ------------------------------------------
-- 0. FUNCIÓN GENÉRICA PARA actualizado_at
-- ------------------------------------------
CREATE OR REPLACE FUNCTION actualizar_timestamp()
RETURNS TRIGGER AS $$
BEGIN
    NEW.actualizado_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;


-- ==========================================
-- SPRINT 1: TABLAS BASE, PROVEEDORES Y AUDITORÍA
-- ==========================================

-- 1. Tabla de Auditoría
CREATE TABLE registro_auditoria (
    id BIGSERIAL PRIMARY KEY,
    tabla_afectada VARCHAR(50) NOT NULL,
    accion VARCHAR(20) NOT NULL,
    usuario_id BIGINT,
    detalle JSONB,
    creado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE TRIGGER trg_auditoria_actualizado_at
BEFORE UPDATE ON registro_auditoria
FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

-- 2. Tabla de Usuarios
CREATE TABLE usuario (
    id BIGSERIAL PRIMARY KEY,
    nombre VARCHAR(100) NOT NULL,
    rol VARCHAR(50) NOT NULL CHECK (rol IN ('ADMINISTRADOR', 'GERENTE', 'MECANICO', 'VENDEDOR')),
    username VARCHAR(50) UNIQUE NOT NULL,
    password VARCHAR(255) NOT NULL,
    activo BOOLEAN DEFAULT TRUE,
    creado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE TRIGGER trg_usuario_actualizado_at
BEFORE UPDATE ON usuario
FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

-- 3. Tabla de Clientes
CREATE TABLE cliente (
    id BIGSERIAL PRIMARY KEY,
    documento VARCHAR(20) UNIQUE NOT NULL,
    nombre VARCHAR(100) NOT NULL,
    telefono VARCHAR(20),
    creado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE TRIGGER trg_cliente_actualizado_at
BEFORE UPDATE ON cliente
FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

-- 4. Tabla de Vehículos (Relación 1:N con Cliente)
CREATE TABLE vehiculo (
    id BIGSERIAL PRIMARY KEY,
    cliente_id BIGINT NOT NULL,
    placa VARCHAR(20) UNIQUE NOT NULL,
    marca VARCHAR(50) NOT NULL,
    modelo VARCHAR(50) NOT NULL,
    creado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_cliente FOREIGN KEY (cliente_id) REFERENCES cliente(id) ON DELETE RESTRICT
);
CREATE TRIGGER trg_vehiculo_actualizado_at
BEFORE UPDATE ON vehiculo
FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

-- 5. Tabla de Proveedores
CREATE TABLE proveedor (
    id BIGSERIAL PRIMARY KEY,
    nit VARCHAR(20) UNIQUE NOT NULL,
    nombre VARCHAR(100) NOT NULL,
    telefono VARCHAR(20),
    email VARCHAR(100),
    direccion VARCHAR(150),
    tiempo_entrega_dias INT NOT NULL CHECK (tiempo_entrega_dias >= 0), -- 0 = entrega el mismo día
    activo BOOLEAN DEFAULT TRUE,
    creado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE TRIGGER trg_proveedor_actualizado_at
BEFORE UPDATE ON proveedor
FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

-- 6. Tabla de Piezas (Catálogo e Inventario)
CREATE TABLE pieza (
    id BIGSERIAL PRIMARY KEY,
    sku VARCHAR(50) UNIQUE NOT NULL,
    nombre VARCHAR(100) NOT NULL,
    categoria VARCHAR(50) NOT NULL CHECK (categoria IN ('Repuesto', 'Accesorio')),
    precio_venta DECIMAL(10,2) NOT NULL CHECK (precio_venta >= 0),
    stock_actual INT NOT NULL CHECK (stock_actual >= 0),
    stock_minimo INT NOT NULL CHECK (stock_minimo >= 0),
    creado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE TRIGGER trg_pieza_actualizado_at
BEFORE UPDATE ON pieza
FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

-- 7. Tabla Intermedia Pieza_Proveedor
CREATE TABLE pieza_proveedor (
    id BIGSERIAL PRIMARY KEY,
    pieza_id BIGINT NOT NULL,
    proveedor_id BIGINT NOT NULL,
    prioridad INT NOT NULL CHECK (prioridad >= 1),
    costo_pactado DECIMAL(10,2) NOT NULL CHECK (costo_pactado >= 0),
    creado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_pp_pieza FOREIGN KEY (pieza_id) REFERENCES pieza(id) ON DELETE CASCADE,
    CONSTRAINT fk_pp_proveedor FOREIGN KEY (proveedor_id) REFERENCES proveedor(id) ON DELETE RESTRICT,
    CONSTRAINT uq_pieza_proveedor UNIQUE (pieza_id, proveedor_id),
    -- Diferida al COMMIT para permitir intercambiar prioridades entre proveedores sin choque
    CONSTRAINT uq_pieza_prioridad UNIQUE (pieza_id, prioridad) DEFERRABLE INITIALLY DEFERRED
);
CREATE TRIGGER trg_pieza_proveedor_actualizado_at
BEFORE UPDATE ON pieza_proveedor
FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

-- 8. Tabla Movimiento_Inventario
CREATE TABLE movimiento_inventario (
    id BIGSERIAL PRIMARY KEY,
    pieza_id BIGINT NOT NULL,
    tipo_movimiento VARCHAR(20) NOT NULL CHECK (tipo_movimiento IN ('Entrada', 'Salida')),
    cantidad INT NOT NULL CHECK (cantidad > 0),
    creado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_mov_pieza FOREIGN KEY (pieza_id) REFERENCES pieza(id) ON DELETE RESTRICT
);
CREATE TRIGGER trg_mov_inv_actualizado_at
BEFORE UPDATE ON movimiento_inventario
FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();


-- ==========================================
-- SPRINT 2 (S2-T01): ÓRDENES DE TRABAJO, DETALLE Y GARANTÍAS
-- ==========================================

-- 9. Tabla Cabecera: orden_trabajo
CREATE TABLE orden_trabajo (
    id BIGSERIAL PRIMARY KEY,
    vehiculo_id BIGINT NOT NULL,
    mecanico_asignado_id BIGINT NOT NULL,
    vendedor_id BIGINT,
    orden_padre_garantia_id BIGINT,
    estado VARCHAR(20) NOT NULL DEFAULT 'DIAGNOSTICO'
        CHECK (estado IN ('DIAGNOSTICO', 'PENDIENTE', 'EN_PROCESO', 'FINALIZADA', 'ENTREGADA', 'CANCELADA')),
    descripcion_ingreso TEXT NOT NULL,
    viabilidad_tecnica BOOLEAN NOT NULL DEFAULT TRUE,
    costo_mano_obra NUMERIC(12,2) NOT NULL DEFAULT 0 CHECK (costo_mano_obra >= 0),
    total_orden NUMERIC(12,2) NOT NULL DEFAULT 0 CHECK (total_orden >= 0),
    motivo_cancelacion TEXT,
    creado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_ot_vehiculo
        FOREIGN KEY (vehiculo_id) REFERENCES vehiculo(id) ON DELETE RESTRICT,
    CONSTRAINT fk_ot_mecanico
        FOREIGN KEY (mecanico_asignado_id) REFERENCES usuario(id) ON DELETE RESTRICT,
    CONSTRAINT fk_ot_vendedor
        FOREIGN KEY (vendedor_id) REFERENCES usuario(id) ON DELETE RESTRICT,
    CONSTRAINT fk_ot_padre_garantia
        FOREIGN KEY (orden_padre_garantia_id) REFERENCES orden_trabajo(id) ON DELETE RESTRICT,

    -- Si pasa a CANCELADA, exige motivo obligatorio (RF-ORD-03)
    CONSTRAINT chk_ot_motivo_cancelacion
        CHECK (estado <> 'CANCELADA' OR (motivo_cancelacion IS NOT NULL AND LENGTH(TRIM(motivo_cancelacion)) > 0))
);

CREATE TRIGGER trg_orden_trabajo_actualizado_at
BEFORE UPDATE ON orden_trabajo
FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

CREATE INDEX idx_ot_vehiculo ON orden_trabajo(vehiculo_id);
CREATE INDEX idx_ot_mecanico_estado ON orden_trabajo(mecanico_asignado_id, estado);
CREATE INDEX idx_ot_padre_garantia ON orden_trabajo(orden_padre_garantia_id) WHERE orden_padre_garantia_id IS NOT NULL;

-- 10. Tabla Detalle: detalle_orden (Piezas solicitadas / aprobadas por OT)
CREATE TABLE detalle_orden (
    id BIGSERIAL PRIMARY KEY,
    orden_id BIGINT NOT NULL,
    pieza_id BIGINT NOT NULL,
    cantidad INT NOT NULL CHECK (cantidad > 0),
    precio_unitario_historico NUMERIC(12,2) CHECK (precio_unitario_historico >= 0),
    cubierto_por_garantia BOOLEAN NOT NULL DEFAULT FALSE,
    estado_solicitud VARCHAR(20) NOT NULL DEFAULT 'SOLICITADA'
        CHECK (estado_solicitud IN ('SOLICITADA', 'APROBADA', 'RECHAZADA', 'REVERTIDA')),
    aprobado_por_id BIGINT,
    creado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_det_orden
        FOREIGN KEY (orden_id) REFERENCES orden_trabajo(id) ON DELETE CASCADE,
    CONSTRAINT fk_det_pieza
        FOREIGN KEY (pieza_id) REFERENCES pieza(id) ON DELETE RESTRICT,
    CONSTRAINT fk_det_aprobado_por
        FOREIGN KEY (aprobado_por_id) REFERENCES usuario(id) ON DELETE RESTRICT,

    -- Cuando se aprueba la pieza, debe quedar congelado el precio histórico y quién aprobó
    CONSTRAINT chk_det_aprobacion_completa
        CHECK (
            estado_solicitud <> 'APROBADA'
            OR (precio_unitario_historico IS NOT NULL AND aprobado_por_id IS NOT NULL)
        )
);

CREATE TRIGGER trg_detalle_orden_actualizado_at
BEFORE UPDATE ON detalle_orden
FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

CREATE INDEX idx_detalle_orden_orden ON detalle_orden(orden_id);
CREATE INDEX idx_detalle_orden_pieza ON detalle_orden(pieza_id);

-- 11. Tabla Certificado y Checklist Técnico: garantia_orden (Relación 1:1 con orden_trabajo)
CREATE TABLE garantia_orden (
    id BIGSERIAL PRIMARY KEY,
    orden_id BIGINT NOT NULL UNIQUE,
    km_entrega INT NOT NULL CHECK (km_entrega >= 0),
    dias_cobertura INT NOT NULL DEFAULT 30 CHECK (dias_cobertura > 0),
    km_limite_cobertura INT NOT NULL CHECK (km_limite_cobertura >= km_entrega),
    fecha_vencimiento DATE NOT NULL,

    -- Los 5 checks técnicos obligatorios de respaldo (E-02 / RF-ORD-04)
    chk_torque_seguridad BOOLEAN NOT NULL DEFAULT FALSE,
    chk_frenos_transmision BOOLEAN NOT NULL DEFAULT FALSE,
    chk_sistema_electrico BOOLEAN NOT NULL DEFAULT FALSE,
    chk_estanqueidad_empaques BOOLEAN NOT NULL DEFAULT FALSE,
    chk_prueba_ruta_aprobada BOOLEAN NOT NULL DEFAULT FALSE,

    series_lotes_piezas TEXT,
    observaciones_tecnicas TEXT,
    estado_garantia VARCHAR(30) NOT NULL DEFAULT 'VIGENTE'
        CHECK (estado_garantia IN ('VIGENTE', 'VENCIDA', 'RECLAMADA', 'ANULADA_POR_MANIPULACION')),
    creado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_garantia_orden
        FOREIGN KEY (orden_id) REFERENCES orden_trabajo(id) ON DELETE CASCADE,
    CONSTRAINT chk_garantia_fecha_valida
        CHECK (fecha_vencimiento >= CAST(creado_at AS DATE))
);

CREATE TRIGGER trg_garantia_orden_actualizado_at
BEFORE UPDATE ON garantia_orden
FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

CREATE INDEX idx_garantia_estado_vencimiento ON garantia_orden(estado_garantia, fecha_vencimiento);


-- ==========================================
-- SPRINT 2 (S2-T02): LÓGICA TRANSACCIONAL, GARANTÍAS Y AUDITORÍA
-- ==========================================

-- 1. Función SQL de Descuento Atómico al Aprobar Piezas (RF-INV-02 / FL-04)
CREATE OR REPLACE FUNCTION fn_aprobar_pieza_orden(
    p_detalle_id BIGINT,
    p_admin_id BIGINT
) RETURNS VOID AS $$
DECLARE
    v_rol_admin VARCHAR(50);
    v_activo_admin BOOLEAN;
    v_orden_id BIGINT;
    v_orden_estado VARCHAR(20);
    v_pieza_id BIGINT;
    v_pieza_nombre VARCHAR(100);
    v_cantidad INT;
    v_estado_solicitud VARCHAR(20);
    v_stock_actual INT;
    v_precio_venta NUMERIC(12,2);
BEGIN
    SELECT rol, activo INTO v_rol_admin, v_activo_admin
    FROM usuario WHERE id = p_admin_id;

    IF NOT FOUND OR v_activo_admin IS NOT TRUE OR v_rol_admin <> 'ADMINISTRADOR' THEN
        RAISE EXCEPTION 'Acceso denegado: solo un ADMINISTRADOR activo puede aprobar piezas (usuario_id=%).', p_admin_id;
    END IF;

    SELECT orden_id, pieza_id, cantidad, estado_solicitud
    INTO v_orden_id, v_pieza_id, v_cantidad, v_estado_solicitud
    FROM detalle_orden
    WHERE id = p_detalle_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'No existe el detalle de orden con id=%.', p_detalle_id;
    END IF;

    IF v_estado_solicitud <> 'SOLICITADA' THEN
        RAISE EXCEPTION 'Solo se pueden aprobar piezas en estado SOLICITADA (estado actual: %).', v_estado_solicitud;
    END IF;

    SELECT estado INTO v_orden_estado FROM orden_trabajo WHERE id = v_orden_id;
    IF v_orden_estado IN ('FINALIZADA', 'ENTREGADA', 'CANCELADA') THEN
        RAISE EXCEPTION 'No se pueden aprobar piezas en una orden con estado %.', v_orden_estado;
    END IF;

    SELECT nombre, stock_actual, precio_venta
    INTO v_pieza_nombre, v_stock_actual, v_precio_venta
    FROM pieza
    WHERE id = v_pieza_id
    FOR UPDATE;

    IF v_stock_actual < v_cantidad THEN
        RAISE EXCEPTION 'Stock insuficiente para "%" (disponible: %, solicitado: %, faltante: %).',
            v_pieza_nombre, v_stock_actual, v_cantidad, (v_cantidad - v_stock_actual);
    END IF;

    -- Activar bandera local para que el trigger genérico no duplique el evento de negocio
    PERFORM set_config('app.skip_audit_trigger', 'true', TRUE);

    UPDATE pieza
    SET stock_actual = stock_actual - v_cantidad
    WHERE id = v_pieza_id;

    UPDATE detalle_orden
    SET estado_solicitud = 'APROBADA',
        precio_unitario_historico = v_precio_venta,
        aprobado_por_id = p_admin_id
    WHERE id = p_detalle_id;

    PERFORM set_config('app.skip_audit_trigger', 'false', TRUE);

    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad)
    VALUES (v_pieza_id, 'Salida', v_cantidad);

    INSERT INTO registro_auditoria (tabla_afectada, accion, usuario_id, detalle)
    VALUES (
        'detalle_orden',
        'APROBACION_PIEZA',
        p_admin_id,
        jsonb_build_object(
            'detalle_id', p_detalle_id,
            'orden_id', v_orden_id,
            'pieza_id', v_pieza_id,
            'cantidad', v_cantidad,
            'precio_congelado', v_precio_venta,
            'stock_restante', (v_stock_actual - v_cantidad)
        )
    );
END;
$$ LANGUAGE plpgsql;

-- 2. Trigger de Reverso Automático al Pasar a CANCELADA (HU-09)
CREATE OR REPLACE FUNCTION fn_reverso_cancelacion_ot()
RETURNS TRIGGER AS $$
DECLARE
    r_detalle RECORD;
    v_actor_id BIGINT;
BEGIN
    IF NEW.estado = 'CANCELADA' AND OLD.estado <> 'CANCELADA' THEN
        v_actor_id := COALESCE(
            NULLIF(current_setting('app.current_user_id', TRUE), '')::BIGINT,
            NEW.vendedor_id
        );

        PERFORM set_config('app.skip_audit_trigger', 'true', TRUE);

        FOR r_detalle IN
            SELECT id, pieza_id, cantidad
            FROM detalle_orden
            WHERE orden_id = NEW.id AND estado_solicitud = 'APROBADA'
            FOR UPDATE
        LOOP
            UPDATE pieza
            SET stock_actual = stock_actual + r_detalle.cantidad
            WHERE id = r_detalle.pieza_id;

            UPDATE detalle_orden
            SET estado_solicitud = 'REVERTIDA'
            WHERE id = r_detalle.id;

            INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad)
            VALUES (r_detalle.pieza_id, 'Entrada', r_detalle.cantidad);

            INSERT INTO registro_auditoria (tabla_afectada, accion, usuario_id, detalle)
            VALUES (
                'orden_trabajo',
                'REVERSO_STOCK',
                v_actor_id,
                jsonb_build_object(
                    'orden_id', NEW.id,
                    'detalle_id', r_detalle.id,
                    'pieza_id', r_detalle.pieza_id,
                    'cantidad_devuelta', r_detalle.cantidad,
                    'motivo_cancelacion', NEW.motivo_cancelacion
                )
            );
        END LOOP;

        PERFORM set_config('app.skip_audit_trigger', 'false', TRUE);
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_reverso_cancelacion_ot
AFTER UPDATE OF estado ON orden_trabajo
FOR EACH ROW EXECUTE FUNCTION fn_reverso_cancelacion_ot();

-- 3. Función de Validación Automática de Vigencia de Garantía (Fecha y Kilometraje)
CREATE OR REPLACE FUNCTION fn_validar_vigencia_garantia(
    p_garantia_id BIGINT,
    p_km_actual INT,
    p_fecha_consulta DATE DEFAULT CURRENT_DATE
) RETURNS TABLE (
    garantia_id BIGINT,
    orden_id BIGINT,
    es_valida BOOLEAN,
    estado_actualizado VARCHAR(30),
    motivo_resultado TEXT
) AS $$
DECLARE
    v_garantia garantia_orden%ROWTYPE;
    v_nuevo_estado VARCHAR(30);
    v_motivo TEXT;
    v_valida BOOLEAN := FALSE;
BEGIN
    SELECT * INTO v_garantia FROM garantia_orden WHERE id = p_garantia_id FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'No existe certificado de garantía con id=%.', p_garantia_id;
    END IF;

    IF p_km_actual < v_garantia.km_entrega THEN
        RAISE EXCEPTION 'El kilometraje actual (% km) no puede ser menor al kilometraje de entrega (% km).',
            p_km_actual, v_garantia.km_entrega;
    END IF;

    IF v_garantia.estado_garantia IN ('RECLAMADA', 'ANULADA_POR_MANIPULACION') THEN
        v_nuevo_estado := v_garantia.estado_garantia;
        v_motivo := 'Garantía no elegible: estado actual ' || v_garantia.estado_garantia;
    ELSIF p_fecha_consulta > v_garantia.fecha_vencimiento THEN
        v_nuevo_estado := 'VENCIDA';
        v_motivo := FORMAT('Garantía vencida por tiempo (venció el %s, fecha consulta %s).', v_garantia.fecha_vencimiento, p_fecha_consulta);
    ELSIF p_km_actual > v_garantia.km_limite_cobertura THEN
        v_nuevo_estado := 'VENCIDA';
        v_motivo := FORMAT('Garantía vencida por kilometraje (límite %s km, actual %s km).', v_garantia.km_limite_cobertura, p_km_actual);
    ELSE
        v_nuevo_estado := 'VIGENTE';
        v_valida := TRUE;
        v_motivo := FORMAT('Garantía vigente hasta %s o %s km.', v_garantia.fecha_vencimiento, v_garantia.km_limite_cobertura);
    END IF;

    IF v_nuevo_estado <> v_garantia.estado_garantia THEN
        UPDATE garantia_orden
        SET estado_garantia = v_nuevo_estado
        WHERE id = p_garantia_id;
    END IF;

    RETURN QUERY SELECT v_garantia.id, v_garantia.orden_id, v_valida, v_nuevo_estado, v_motivo;
END;
$$ LANGUAGE plpgsql;

-- 4. Función y Triggers Genéricos de Audit Log en Tablas Críticas (CAM-02)
CREATE OR REPLACE FUNCTION fn_audit_log_generico()
RETURNS TRIGGER AS $$
DECLARE
    v_usuario_id BIGINT;
BEGIN
    IF current_setting('app.skip_audit_trigger', TRUE) = 'true' THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    v_usuario_id := NULLIF(current_setting('app.current_user_id', TRUE), '')::BIGINT;

    IF (TG_OP = 'INSERT') THEN
        INSERT INTO registro_auditoria (tabla_afectada, accion, usuario_id, detalle)
        VALUES (TG_TABLE_NAME, 'INSERT', v_usuario_id, jsonb_build_object('registro_id', NEW.id, 'nuevo', to_jsonb(NEW)));
        RETURN NEW;
    ELSIF (TG_OP = 'UPDATE') THEN
        INSERT INTO registro_auditoria (tabla_afectada, accion, usuario_id, detalle)
        VALUES (TG_TABLE_NAME, 'UPDATE', v_usuario_id, jsonb_build_object('registro_id', NEW.id, 'anterior', to_jsonb(OLD), 'nuevo', to_jsonb(NEW)));
        RETURN NEW;
    ELSIF (TG_OP = 'DELETE') THEN
        INSERT INTO registro_auditoria (tabla_afectada, accion, usuario_id, detalle)
        VALUES (TG_TABLE_NAME, 'DELETE', v_usuario_id, jsonb_build_object('registro_id', OLD.id, 'anterior', to_jsonb(OLD)));
        RETURN OLD;
    END IF;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_orden_trabajo
AFTER INSERT OR UPDATE OR DELETE ON orden_trabajo
FOR EACH ROW EXECUTE FUNCTION fn_audit_log_generico();

CREATE TRIGGER trg_audit_detalle_orden
AFTER INSERT OR UPDATE OR DELETE ON detalle_orden
FOR EACH ROW EXECUTE FUNCTION fn_audit_log_generico();

CREATE TRIGGER trg_audit_garantia_orden
AFTER INSERT OR UPDATE OR DELETE ON garantia_orden
FOR EACH ROW EXECUTE FUNCTION fn_audit_log_generico();

CREATE TRIGGER trg_audit_pieza
AFTER INSERT OR UPDATE OR DELETE ON pieza
FOR EACH ROW EXECUTE FUNCTION fn_audit_log_generico();


-- ============================================================================
-- SPRINT 3 - TAREA S3-T01 (SCRUM-29)
-- Tablas: venta_mostrador, detalle_venta, pago y mov_caja
-- ============================================================================

-- 1. Tabla de Ventas de Mostrador
CREATE TABLE IF NOT EXISTS venta_mostrador (
    id BIGSERIAL PRIMARY KEY,
    cliente_id BIGINT NULL,
    vendedor_id BIGINT NOT NULL,
    fecha_venta TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    total NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (total >= 0),
    estado VARCHAR(20) NOT NULL DEFAULT 'COMPLETADA'
        CHECK (estado IN ('PENDIENTE', 'COMPLETADA', 'ANULADA')),
    observaciones TEXT,
    creado_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_venta_cliente
        FOREIGN KEY (cliente_id) REFERENCES cliente(id) ON DELETE RESTRICT,
    CONSTRAINT fk_venta_vendedor
        FOREIGN KEY (vendedor_id) REFERENCES usuario(id) ON DELETE RESTRICT
);

-- 2. Tabla de Detalle de Venta de Mostrador
CREATE TABLE IF NOT EXISTS detalle_venta (
    id BIGSERIAL PRIMARY KEY,
    venta_id BIGINT NOT NULL,
    pieza_id BIGINT NOT NULL,
    cantidad INT NOT NULL CHECK (cantidad > 0),
    precio_unitario_historico NUMERIC(12, 2) NOT NULL CHECK (precio_unitario_historico >= 0),
    subtotal NUMERIC(12, 2) NOT NULL CHECK (subtotal >= 0),
    creado_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_detalle_venta_cabecera
        FOREIGN KEY (venta_id) REFERENCES venta_mostrador(id) ON DELETE CASCADE,
    CONSTRAINT fk_detalle_venta_pieza
        FOREIGN KEY (pieza_id) REFERENCES pieza(id) ON DELETE RESTRICT
);

-- 3. Tabla de Pagos (Orden de Trabajo o Venta de Mostrador)
CREATE TABLE IF NOT EXISTS pago (
    id BIGSERIAL PRIMARY KEY,
    orden_id BIGINT NULL,
    venta_id BIGINT NULL,
    usuario_id BIGINT NOT NULL,
    metodo_pago VARCHAR(30) NOT NULL
        CHECK (metodo_pago IN ('EFECTIVO', 'TARJETA', 'TRANSFERENCIA', 'NEQUI', 'DAVIPLATA')),
    monto NUMERIC(12, 2) NOT NULL CHECK (monto > 0),
    referencia_comprobante VARCHAR(100),
    fecha_pago TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    creado_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_pago_orden
        FOREIGN KEY (orden_id) REFERENCES orden_trabajo(id) ON DELETE RESTRICT,
    CONSTRAINT fk_pago_venta
        FOREIGN KEY (venta_id) REFERENCES venta_mostrador(id) ON DELETE RESTRICT,
    CONSTRAINT fk_pago_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuario(id) ON DELETE RESTRICT,
    CONSTRAINT chk_pago_origen_exclusivo CHECK (
        (orden_id IS NOT NULL AND venta_id IS NULL) OR
        (orden_id IS NULL AND venta_id IS NOT NULL)
    )
);

-- 4. Tabla de Movimientos de Caja (Arqueo e Ingresos/Egresos)
CREATE TABLE IF NOT EXISTS mov_caja (
    id BIGSERIAL PRIMARY KEY,
    pago_id BIGINT NULL,
    usuario_id BIGINT NOT NULL,
    tipo_movimiento VARCHAR(20) NOT NULL
        CHECK (tipo_movimiento IN ('INGRESO', 'EGRESO')),
    concepto VARCHAR(150) NOT NULL,
    metodo_pago VARCHAR(30) NOT NULL
        CHECK (metodo_pago IN ('EFECTIVO', 'TARJETA', 'TRANSFERENCIA', 'NEQUI', 'DAVIPLATA')),
    monto NUMERIC(12, 2) NOT NULL CHECK (monto > 0),
    fecha_movimiento TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    creado_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_mov_caja_pago
        FOREIGN KEY (pago_id) REFERENCES pago(id) ON DELETE RESTRICT,
    CONSTRAINT fk_mov_caja_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuario(id) ON DELETE RESTRICT
);

-- Índices para consultas transaccionales y futuras vistas BI (S3-T02)
CREATE INDEX IF NOT EXISTS idx_venta_mostrador_vendedor ON venta_mostrador(vendedor_id);
CREATE INDEX IF NOT EXISTS idx_venta_mostrador_fecha ON venta_mostrador(fecha_venta);
CREATE INDEX IF NOT EXISTS idx_detalle_venta_venta ON detalle_venta(venta_id);
CREATE INDEX IF NOT EXISTS idx_detalle_venta_pieza ON detalle_venta(pieza_id);
CREATE INDEX IF NOT EXISTS idx_pago_orden ON pago(orden_id);
CREATE INDEX IF NOT EXISTS idx_pago_venta ON pago(venta_id);
CREATE INDEX IF NOT EXISTS idx_pago_fecha ON pago(fecha_pago);
CREATE INDEX IF NOT EXISTS idx_mov_caja_fecha ON mov_caja(fecha_movimiento);
CREATE INDEX IF NOT EXISTS idx_mov_caja_tipo ON mov_caja(tipo_movimiento);
CREATE UNIQUE INDEX IF NOT EXISTS uq_mov_caja_pago_id ON mov_caja(pago_id) WHERE pago_id IS NOT NULL;

-- Triggers de actualización de timestamp (reutilizando función del Sprint 1)
DROP TRIGGER IF EXISTS trg_venta_mostrador_actualizado ON venta_mostrador;
CREATE TRIGGER trg_venta_mostrador_actualizado
    BEFORE UPDATE ON venta_mostrador
    FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

DROP TRIGGER IF EXISTS trg_detalle_venta_actualizado ON detalle_venta;
CREATE TRIGGER trg_detalle_venta_actualizado
    BEFORE UPDATE ON detalle_venta
    FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

DROP TRIGGER IF EXISTS trg_pago_actualizado ON pago;
CREATE TRIGGER trg_pago_actualizado
    BEFORE UPDATE ON pago
    FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

DROP TRIGGER IF EXISTS trg_mov_caja_actualizado ON mov_caja;
CREATE TRIGGER trg_mov_caja_actualizado
    BEFORE UPDATE ON mov_caja
    FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

-- Triggers de auditoría automática (reutilizando función del Sprint 2)
DROP TRIGGER IF EXISTS trg_audit_venta_mostrador ON venta_mostrador;
CREATE TRIGGER trg_audit_venta_mostrador
    AFTER INSERT OR UPDATE OR DELETE ON venta_mostrador
    FOR EACH ROW EXECUTE FUNCTION fn_audit_log_generico();

DROP TRIGGER IF EXISTS trg_audit_detalle_venta ON detalle_venta;
CREATE TRIGGER trg_audit_detalle_venta
    AFTER INSERT OR UPDATE OR DELETE ON detalle_venta
    FOR EACH ROW EXECUTE FUNCTION fn_audit_log_generico();

DROP TRIGGER IF EXISTS trg_audit_pago ON pago;
CREATE TRIGGER trg_audit_pago
    AFTER INSERT OR UPDATE OR DELETE ON pago
    FOR EACH ROW EXECUTE FUNCTION fn_audit_log_generico();

DROP TRIGGER IF EXISTS trg_audit_mov_caja ON mov_caja;
CREATE TRIGGER trg_audit_mov_caja
    AFTER INSERT OR UPDATE OR DELETE ON mov_caja
    FOR EACH ROW EXECUTE FUNCTION fn_audit_log_generico();

-- ============================================================================
-- SPRINT 3 - TAREA S3-T01b (SCRUM-30)
-- Tablas: pedido_proveedor, detalle_pedido_proveedor y función de reasignación
-- ============================================================================

-- 1. Tabla Cabecera de Pedidos a Proveedor
CREATE TABLE IF NOT EXISTS pedido_proveedor (
    id BIGSERIAL PRIMARY KEY,
    proveedor_id BIGINT NOT NULL,
    usuario_id BIGINT NOT NULL,
    pedido_origen_id BIGINT NULL,
    fecha_pedido TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_entrega_estimada DATE NOT NULL,
    fecha_entrega_real TIMESTAMP NULL,
    estado VARCHAR(20) NOT NULL DEFAULT 'GENERADO'
        CHECK (estado IN ('GENERADO', 'ENVIADO', 'RECIBIDO', 'INCUMPLIDO', 'REASIGNADO')),
    total_costo NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (total_costo >= 0),
    motivo_incumplimiento TEXT NULL,
    creado_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_pedido_proveedor
        FOREIGN KEY (proveedor_id) REFERENCES proveedor(id) ON DELETE RESTRICT,
    CONSTRAINT fk_pedido_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuario(id) ON DELETE RESTRICT,
    CONSTRAINT fk_pedido_origen
        FOREIGN KEY (pedido_origen_id) REFERENCES pedido_proveedor(id) ON DELETE RESTRICT,
    CONSTRAINT chk_pedido_motivo_incumplimiento CHECK (
        estado NOT IN ('INCUMPLIDO', 'REASIGNADO')
        OR (motivo_incumplimiento IS NOT NULL AND LENGTH(TRIM(motivo_incumplimiento)) > 0)
    )
);

-- 2. Tabla Detalle de Pedidos a Proveedor
CREATE TABLE IF NOT EXISTS detalle_pedido_proveedor (
    id BIGSERIAL PRIMARY KEY,
    pedido_id BIGINT NOT NULL,
    pieza_id BIGINT NOT NULL,
    cantidad INT NOT NULL CHECK (cantidad > 0),
    costo_unitario_pactado NUMERIC(12, 2) NOT NULL CHECK (costo_unitario_pactado >= 0),
    subtotal NUMERIC(12, 2) NOT NULL CHECK (subtotal >= 0),
    creado_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_det_pedido_cabecera
        FOREIGN KEY (pedido_id) REFERENCES pedido_proveedor(id) ON DELETE CASCADE,
    CONSTRAINT fk_det_pedido_pieza
        FOREIGN KEY (pieza_id) REFERENCES pieza(id) ON DELETE RESTRICT,
    CONSTRAINT uq_pedido_proveedor_pieza UNIQUE (pedido_id, pieza_id)
);

-- Índices para consultas operativas y métricas de cumplimiento (S3-T02)
CREATE INDEX IF NOT EXISTS idx_pedido_proveedor_prov ON pedido_proveedor(proveedor_id);
CREATE INDEX IF NOT EXISTS idx_pedido_proveedor_estado ON pedido_proveedor(estado);
CREATE INDEX IF NOT EXISTS idx_pedido_proveedor_origen ON pedido_proveedor(pedido_origen_id)
    WHERE pedido_origen_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_det_pedido_pedido ON detalle_pedido_proveedor(pedido_id);
CREATE INDEX IF NOT EXISTS idx_det_pedido_pieza ON detalle_pedido_proveedor(pieza_id);

-- Triggers de actualización de timestamp
DROP TRIGGER IF EXISTS trg_pedido_proveedor_actualizado ON pedido_proveedor;
CREATE TRIGGER trg_pedido_proveedor_actualizado
    BEFORE UPDATE ON pedido_proveedor
    FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

DROP TRIGGER IF EXISTS trg_det_pedido_proveedor_actualizado ON detalle_pedido_proveedor;
CREATE TRIGGER trg_det_pedido_proveedor_actualizado
    BEFORE UPDATE ON detalle_pedido_proveedor
    FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

-- Triggers de auditoría automática
DROP TRIGGER IF EXISTS trg_audit_pedido_proveedor ON pedido_proveedor;
CREATE TRIGGER trg_audit_pedido_proveedor
    AFTER INSERT OR UPDATE OR DELETE ON pedido_proveedor
    FOR EACH ROW EXECUTE FUNCTION fn_audit_log_generico();

DROP TRIGGER IF EXISTS trg_audit_det_pedido_proveedor ON detalle_pedido_proveedor;
CREATE TRIGGER trg_audit_det_pedido_proveedor
    AFTER INSERT OR UPDATE OR DELETE ON detalle_pedido_proveedor
    FOR EACH ROW EXECUTE FUNCTION fn_audit_log_generico();

-- 3. Función Transaccional de Reasignación a Proveedor Alternativo (CAM-13)
CREATE OR REPLACE FUNCTION fn_reasignar_pedido_proveedor(
    p_pedido_id BIGINT,
    p_nuevo_proveedor_id BIGINT,
    p_usuario_id BIGINT,
    p_motivo TEXT
) RETURNS BIGINT AS $$
DECLARE
    v_rol_usuario VARCHAR(50);
    v_activo_usuario BOOLEAN;
    v_pedido pedido_proveedor%ROWTYPE;
    v_nuevo_prov proveedor%ROWTYPE;
    v_nuevo_pedido_id BIGINT;
    v_total_nuevo NUMERIC(12, 2) := 0;
    v_costo_item NUMERIC(12, 2);
    r_item RECORD;
BEGIN
    SELECT rol, activo INTO v_rol_usuario, v_activo_usuario
    FROM usuario
    WHERE id = p_usuario_id;

    IF NOT FOUND OR v_activo_usuario IS NOT TRUE OR v_rol_usuario <> 'ADMINISTRADOR' THEN
        RAISE EXCEPTION 'Acceso denegado: solo un ADMINISTRADOR activo puede reasignar pedidos a proveedor (usuario_id=%).', p_usuario_id;
    END IF;

    IF p_motivo IS NULL OR LENGTH(TRIM(p_motivo)) = 0 THEN
        RAISE EXCEPTION 'Debe indicar un motivo obligatorio para reasignar el pedido.';
    END IF;

    SELECT * INTO v_pedido
    FROM pedido_proveedor
    WHERE id = p_pedido_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'No existe el pedido a proveedor con id=%.', p_pedido_id;
    END IF;

    IF v_pedido.estado IN ('RECIBIDO', 'REASIGNADO') THEN
        RAISE EXCEPTION 'No se puede reasignar un pedido en estado %.', v_pedido.estado;
    END IF;

    IF v_pedido.proveedor_id = p_nuevo_proveedor_id THEN
        RAISE EXCEPTION 'El proveedor alternativo debe ser distinto al proveedor actual (id=%).', p_nuevo_proveedor_id;
    END IF;

    SELECT * INTO v_nuevo_prov
    FROM proveedor
    WHERE id = p_nuevo_proveedor_id;

    IF NOT FOUND OR v_nuevo_prov.activo IS NOT TRUE THEN
        RAISE EXCEPTION 'El proveedor alternativo (id=%) no existe o está inactivo.', p_nuevo_proveedor_id;
    END IF;

    -- Evitar duplicidad de logs crudos durante la reasignación
    PERFORM set_config('app.skip_audit_trigger', 'true', TRUE);

    -- 1. Marcar el pedido original como REASIGNADO
    UPDATE pedido_proveedor
    SET estado = 'REASIGNADO',
        motivo_incumplimiento = TRIM(p_motivo)
    WHERE id = p_pedido_id;

    -- 2. Crear nuevo pedido en estado GENERADO apuntando al pedido incumplido
    INSERT INTO pedido_proveedor (
        proveedor_id,
        usuario_id,
        pedido_origen_id,
        fecha_entrega_estimada,
        estado,
        total_costo
    ) VALUES (
        p_nuevo_proveedor_id,
        p_usuario_id,
        p_pedido_id,
        CURRENT_DATE + v_nuevo_prov.tiempo_entrega_dias,
        'GENERADO',
        0
    )
    RETURNING id INTO v_nuevo_pedido_id;

    -- 3. Trasladar ítems actualizando costo pactado con el nuevo proveedor
    FOR r_item IN
        SELECT pieza_id, cantidad, costo_unitario_pactado
        FROM detalle_pedido_proveedor
        WHERE pedido_id = p_pedido_id
    LOOP
        SELECT pp.costo_pactado
        INTO v_costo_item
        FROM pieza_proveedor pp
        WHERE pp.pieza_id = r_item.pieza_id
          AND pp.proveedor_id = p_nuevo_proveedor_id
          AND pp.costo_pactado IS NOT NULL
        ORDER BY pp.prioridad ASC
        LIMIT 1;

        IF v_costo_item IS NULL THEN
            RAISE EXCEPTION 'El proveedor alternativo (id=%) no está asociado o no tiene costo pactado para la pieza_id=%.', p_nuevo_proveedor_id, r_item.pieza_id;
        END IF;

        INSERT INTO detalle_pedido_proveedor (
            pedido_id,
            pieza_id,
            cantidad,
            costo_unitario_pactado,
            subtotal
        ) VALUES (
            v_nuevo_pedido_id,
            r_item.pieza_id,
            r_item.cantidad,
            v_costo_item,
            r_item.cantidad * v_costo_item
        );

        v_total_nuevo := v_total_nuevo + (r_item.cantidad * v_costo_item);
    END LOOP;

    UPDATE pedido_proveedor
    SET total_costo = v_total_nuevo
    WHERE id = v_nuevo_pedido_id;

    PERFORM set_config('app.skip_audit_trigger', 'false', TRUE);

    -- 4. Registrar evento de negocio en auditoría (accion <= 20 chars)
    INSERT INTO registro_auditoria (tabla_afectada, accion, usuario_id, detalle)
    VALUES (
        'pedido_proveedor',
        'REASIGNACION',
        p_usuario_id,
        jsonb_build_object(
            'pedido_original_id', p_pedido_id,
            'pedido_nuevo_id', v_nuevo_pedido_id,
            'proveedor_anterior_id', v_pedido.proveedor_id,
            'proveedor_nuevo_id', p_nuevo_proveedor_id,
            'nuevo_total_costo', v_total_nuevo,
            'motivo', TRIM(p_motivo)
        )
    );

    RETURN v_nuevo_pedido_id;
END;
$$ LANGUAGE plpgsql;


-- ============================================================================
-- SPRINT 3 - TAREA S3-T02 (SCRUM-31)
-- Definición de granularidad (DIA, SEMANA, MES) y Vistas SQL de BI
-- ============================================================================

-- 1. Vista P&L usando p.fecha_pago (aprovecha idx_pago_fecha)
CREATE OR REPLACE VIEW vw_bi_ingresos_pnl AS
WITH granularidades AS (
    SELECT unnest(ARRAY['DIA', 'SEMANA', 'MES']) AS granularidad
),
ingresos_ot AS (
    SELECT
        g.granularidad,
        CASE g.granularidad
            WHEN 'DIA' THEN DATE_TRUNC('day', p.fecha_pago)::DATE
            WHEN 'SEMANA' THEN DATE_TRUNC('week', p.fecha_pago)::DATE
            WHEN 'MES' THEN DATE_TRUNC('month', p.fecha_pago)::DATE
        END AS periodo,
        COUNT(DISTINCT p.orden_id) AS cantidad_ordenes_pagadas,
        COALESCE(SUM(p.monto), 0)::NUMERIC(14, 2) AS ingresos_taller
    FROM pago p
    CROSS JOIN granularidades g
    WHERE p.orden_id IS NOT NULL
    GROUP BY g.granularidad, periodo
),
ingresos_mostrador AS (
    SELECT
        g.granularidad,
        CASE g.granularidad
            WHEN 'DIA' THEN DATE_TRUNC('day', p.fecha_pago)::DATE
            WHEN 'SEMANA' THEN DATE_TRUNC('week', p.fecha_pago)::DATE
            WHEN 'MES' THEN DATE_TRUNC('month', p.fecha_pago)::DATE
        END AS periodo,
        COUNT(DISTINCT p.venta_id) AS cantidad_ventas_mostrador,
        COALESCE(SUM(p.monto), 0)::NUMERIC(14, 2) AS ingresos_mostrador
    FROM pago p
    CROSS JOIN granularidades g
    WHERE p.venta_id IS NOT NULL
    GROUP BY g.granularidad, periodo
),
costos_abastecimiento AS (
    SELECT
        g.granularidad,
        CASE g.granularidad
            WHEN 'DIA' THEN DATE_TRUNC('day', COALESCE(pp.fecha_entrega_real, pp.fecha_pedido))::DATE
            WHEN 'SEMANA' THEN DATE_TRUNC('week', COALESCE(pp.fecha_entrega_real, pp.fecha_pedido))::DATE
            WHEN 'MES' THEN DATE_TRUNC('month', COALESCE(pp.fecha_entrega_real, pp.fecha_pedido))::DATE
        END AS periodo,
        COALESCE(SUM(pp.total_costo), 0)::NUMERIC(14, 2) AS egresos_compras_proveedor
    FROM pedido_proveedor pp
    CROSS JOIN granularidades g
    WHERE pp.estado = 'RECIBIDO'
    GROUP BY g.granularidad, periodo
),
periodos_base AS (
    SELECT granularidad, periodo FROM ingresos_ot
    UNION
    SELECT granularidad, periodo FROM ingresos_mostrador
    UNION
    SELECT granularidad, periodo FROM costos_abastecimiento
)
SELECT
    pb.granularidad,
    pb.periodo,
    COALESCE(iot.cantidad_ordenes_pagadas, 0) AS cantidad_ordenes_pagadas,
    COALESCE(im.cantidad_ventas_mostrador, 0) AS cantidad_ventas_mostrador,
    COALESCE(iot.ingresos_taller, 0.00) AS ingresos_taller,
    COALESCE(im.ingresos_mostrador, 0.00) AS ingresos_mostrador,
    (COALESCE(iot.ingresos_taller, 0.00) + COALESCE(im.ingresos_mostrador, 0.00))::NUMERIC(14, 2) AS ingresos_totales,
    COALESCE(ca.egresos_compras_proveedor, 0.00) AS egresos_compras_proveedor,
    ((COALESCE(iot.ingresos_taller, 0.00) + COALESCE(im.ingresos_mostrador, 0.00))
        - COALESCE(ca.egresos_compras_proveedor, 0.00))::NUMERIC(14, 2) AS margen_operativo_neto
FROM periodos_base pb
LEFT JOIN ingresos_ot iot ON iot.granularidad = pb.granularidad AND iot.periodo = pb.periodo
LEFT JOIN ingresos_mostrador im ON im.granularidad = pb.granularidad AND im.periodo = pb.periodo
LEFT JOIN costos_abastecimiento ca ON ca.granularidad = pb.granularidad AND ca.periodo = pb.periodo;



-- 2. Vista Ventas por Vendedor usando vm.fecha_venta (aprovecha idx_venta_mostrador_fecha)
CREATE OR REPLACE VIEW vw_bi_ventas_vendedor AS
WITH granularidades AS (
    SELECT unnest(ARRAY['DIA', 'SEMANA', 'MES']) AS granularidad
),
operaciones_vendedor AS (
    SELECT
        vm.vendedor_id,
        'MOSTRADOR'::VARCHAR(20) AS canal,
        vm.total AS monto,
        vm.fecha_venta AS fecha
    FROM venta_mostrador vm
    WHERE vm.estado = 'COMPLETADA'
    UNION ALL
    SELECT
        ot.vendedor_id,
        'TALLER'::VARCHAR(20) AS canal,
        ot.total_orden AS monto,
        ot.creado_at AS fecha
    FROM orden_trabajo ot
    WHERE ot.vendedor_id IS NOT NULL
      AND ot.estado IN ('FINALIZADA', 'ENTREGADA')
)
SELECT
    g.granularidad,
    CASE g.granularidad
        WHEN 'DIA' THEN DATE_TRUNC('day', ov.fecha)::DATE
        WHEN 'SEMANA' THEN DATE_TRUNC('week', ov.fecha)::DATE
        WHEN 'MES' THEN DATE_TRUNC('month', ov.fecha)::DATE
    END AS periodo,
    u.id AS vendedor_id,
    u.nombre AS vendedor_nombre,
    COUNT(*) AS total_operaciones,
    COUNT(*) FILTER (WHERE ov.canal = 'MOSTRADOR') AS operaciones_mostrador,
    COUNT(*) FILTER (WHERE ov.canal = 'TALLER') AS operaciones_taller,
    COALESCE(SUM(ov.monto), 0)::NUMERIC(14, 2) AS monto_total_vendido,
    COALESCE(AVG(ov.monto), 0)::NUMERIC(14, 2) AS ticket_promedio
FROM operaciones_vendedor ov
JOIN usuario u ON u.id = ov.vendedor_id
CROSS JOIN granularidades g
GROUP BY g.granularidad, periodo, u.id, u.nombre;


-- 3. Vista de Rotación y Ritmo de Compra por Pieza
CREATE OR REPLACE VIEW vw_bi_rotacion_ritmo_piezas AS
WITH salidas_30d AS (
    SELECT
        pieza_id,
        SUM(cantidad) AS unidades_consumidas_30d
    FROM (
        SELECT dv.pieza_id, dv.cantidad
        FROM detalle_venta dv
        JOIN venta_mostrador vm ON vm.id = dv.venta_id
        WHERE vm.estado = 'COMPLETADA'
          AND vm.creado_at >= CURRENT_TIMESTAMP - INTERVAL '30 days'
        UNION ALL
        SELECT do2.pieza_id, do2.cantidad
        FROM detalle_orden do2
        JOIN orden_trabajo ot ON ot.id = do2.orden_id
        WHERE do2.estado_solicitud = 'APROBADA'
          AND ot.estado <> 'CANCELADA'
          AND do2.creado_at >= CURRENT_TIMESTAMP - INTERVAL '30 days'
    ) s
    GROUP BY pieza_id
),
compras_30d AS (
    SELECT
        dpp.pieza_id,
        SUM(dpp.cantidad) AS unidades_compradas_30d,
        COUNT(DISTINCT pp.id) AS pedidos_recibidos_30d
    FROM detalle_pedido_proveedor dpp
    JOIN pedido_proveedor pp ON pp.id = dpp.pedido_id
    WHERE pp.estado = 'RECIBIDO'
      AND COALESCE(pp.fecha_entrega_real, pp.creado_at) >= CURRENT_TIMESTAMP - INTERVAL '30 days'
    GROUP BY dpp.pieza_id
)
SELECT
    p.id AS pieza_id,
    p.sku,
    p.nombre AS pieza_nombre,
    p.categoria,
    p.stock_actual,
    p.stock_minimo,
    p.precio_venta,
    COALESCE(s.unidades_consumidas_30d, 0) AS unidades_salidas_30d,
    COALESCE(c.unidades_compradas_30d, 0) AS unidades_compradas_30d,
    COALESCE(c.pedidos_recibidos_30d, 0) AS frecuencia_compra_30d,
    ROUND(COALESCE(s.unidades_consumidas_30d, 0) / 30.0, 2) AS ritmo_consumo_diario,
    CASE
        WHEN COALESCE(s.unidades_consumidas_30d, 0) = 0 THEN NULL
        ELSE ROUND(p.stock_actual / (s.unidades_consumidas_30d / 30.0), 1)
    END AS dias_cobertura_estimados,
    CASE
        WHEN COALESCE(s.unidades_consumidas_30d, 0) >= 15 THEN 'ALTA_ROTACION'
        WHEN COALESCE(s.unidades_consumidas_30d, 0) >= 5 THEN 'MEDIA_ROTACION'
        ELSE 'BAJA_ROTACION'
    END AS clasificacion_rotacion
FROM pieza p
LEFT JOIN salidas_30d s ON s.pieza_id = p.id
LEFT JOIN compras_30d c ON c.pieza_id = p.id;


-- 4. Vista de Top de Piezas (Más Vendidas e Instaladas por Granularidad)
CREATE OR REPLACE VIEW vw_bi_top_piezas AS
WITH granularidades AS (
    SELECT unnest(ARRAY['DIA', 'SEMANA', 'MES']) AS granularidad
),
movimientos_piezas AS (
    SELECT
        dv.pieza_id,
        dv.cantidad,
        dv.subtotal AS monto,
        vm.creado_at AS fecha
    FROM detalle_venta dv
    JOIN venta_mostrador vm ON vm.id = dv.venta_id
    WHERE vm.estado = 'COMPLETADA'
    UNION ALL
    SELECT
        do2.pieza_id,
        do2.cantidad,
        CASE WHEN do2.cubierto_por_garantia THEN 0 ELSE (do2.cantidad * COALESCE(do2.precio_unitario_historico, 0)) END AS monto,
        do2.creado_at AS fecha
    FROM detalle_orden do2
    JOIN orden_trabajo ot ON ot.id = do2.orden_id
    WHERE do2.estado_solicitud = 'APROBADA'
      AND ot.estado <> 'CANCELADA'
),
agregado AS (
    SELECT
        g.granularidad,
        CASE g.granularidad
            WHEN 'DIA' THEN DATE_TRUNC('day', mp.fecha)::DATE
            WHEN 'SEMANA' THEN DATE_TRUNC('week', mp.fecha)::DATE
            WHEN 'MES' THEN DATE_TRUNC('month', mp.fecha)::DATE
        END AS periodo,
        p.id AS pieza_id,
        p.sku,
        p.nombre AS pieza_nombre,
        p.categoria,
        SUM(mp.cantidad) AS total_unidades,
        COALESCE(SUM(mp.monto), 0)::NUMERIC(14, 2) AS total_facturado
    FROM movimientos_piezas mp
    JOIN pieza p ON p.id = mp.pieza_id
    CROSS JOIN granularidades g
    GROUP BY g.granularidad, periodo, p.id, p.sku, p.nombre, p.categoria
)
SELECT
    granularidad,
    periodo,
    DENSE_RANK() OVER (PARTITION BY granularidad, periodo ORDER BY total_unidades DESC, total_facturado DESC) AS ranking,
    pieza_id,
    sku,
    pieza_nombre,
    categoria,
    total_unidades,
    total_facturado
FROM agregado;


-- 5. Vista de Tasa de Garantías Activas y Reclamadas
CREATE OR REPLACE VIEW vw_bi_tasa_garantias AS
WITH granularidades AS (
    SELECT unnest(ARRAY['DIA', 'SEMANA', 'MES']) AS granularidad
)
SELECT
    g.granularidad,
    CASE g.granularidad
        WHEN 'DIA' THEN DATE_TRUNC('day', go2.creado_at)::DATE
        WHEN 'SEMANA' THEN DATE_TRUNC('week', go2.creado_at)::DATE
        WHEN 'MES' THEN DATE_TRUNC('month', go2.creado_at)::DATE
    END AS periodo,
    COUNT(go2.id) AS total_garantias_emitidas,
    COUNT(go2.id) FILTER (WHERE go2.estado_garantia = 'VIGENTE' AND go2.fecha_vencimiento >= CURRENT_DATE) AS garantias_activas,
    COUNT(go2.id) FILTER (WHERE go2.estado_garantia = 'VENCIDA' OR (go2.estado_garantia = 'VIGENTE' AND go2.fecha_vencimiento < CURRENT_DATE)) AS garantias_vencidas,
    COUNT(go2.id) FILTER (WHERE go2.estado_garantia = 'RECLAMADA') AS garantias_reclamadas,
    COUNT(go2.id) FILTER (WHERE go2.estado_garantia = 'ANULADA_POR_MANIPULACION') AS garantias_anuladas,
    ROUND(
        (COUNT(go2.id) FILTER (WHERE go2.estado_garantia = 'RECLAMADA')::NUMERIC / NULLIF(COUNT(go2.id), 0)) * 100,
        2
    ) AS tasa_reclamo_porcentaje
FROM garantia_orden go2
CROSS JOIN granularidades g
GROUP BY g.granularidad, periodo;


-- 6. Vista de Cumplimiento y Desempeño de Proveedores
CREATE OR REPLACE VIEW vw_bi_cumplimiento_proveedores AS
SELECT
    pr.id AS proveedor_id,
    pr.nit,
    pr.nombre AS proveedor_nombre,
    pr.tiempo_entrega_dias AS tiempo_pactado_dias,
    pr.activo,
    COUNT(pp.id) AS total_pedidos,
    COUNT(pp.id) FILTER (WHERE pp.estado = 'RECIBIDO') AS pedidos_recibidos,
    COUNT(pp.id) FILTER (
        WHERE pp.estado = 'RECIBIDO'
          AND pp.fecha_entrega_real IS NOT NULL
          AND pp.fecha_entrega_real::DATE <= pp.fecha_entrega_estimada
    ) AS recibidos_a_tiempo,
    COUNT(pp.id) FILTER (
        WHERE pp.estado = 'RECIBIDO'
          AND pp.fecha_entrega_real IS NOT NULL
          AND pp.fecha_entrega_real::DATE > pp.fecha_entrega_estimada
    ) AS recibidos_con_retraso,
    COUNT(pp.id) FILTER (WHERE pp.estado IN ('INCUMPLIDO', 'REASIGNADO')) AS pedidos_incumplidos_o_reasignados,
    ROUND(
        (COUNT(pp.id) FILTER (
            WHERE pp.estado = 'RECIBIDO'
              AND (pp.fecha_entrega_real IS NULL OR pp.fecha_entrega_real::DATE <= pp.fecha_entrega_estimada)
        )::NUMERIC / NULLIF(COUNT(pp.id) FILTER (WHERE pp.estado IN ('RECIBIDO', 'INCUMPLIDO', 'REASIGNADO')), 0)) * 100,
        2
    ) AS tasa_cumplimiento_porcentaje,
    ROUND(
        AVG(EXTRACT(EPOCH FROM (pp.fecha_entrega_real - pp.fecha_pedido)) / 86400.0)
        FILTER (WHERE pp.estado = 'RECIBIDO' AND pp.fecha_entrega_real IS NOT NULL),
        1
    ) AS promedio_dias_entrega_real,
    COALESCE(SUM(pp.total_costo) FILTER (WHERE pp.estado = 'RECIBIDO'), 0)::NUMERIC(14, 2) AS monto_total_comprado
FROM proveedor pr
LEFT JOIN pedido_proveedor pp ON pp.proveedor_id = pr.id
GROUP BY pr.id, pr.nit, pr.nombre, pr.tiempo_entrega_dias, pr.activo;


-- 7. Vista de Arqueo de Caja por Granularidad y Método de Pago
--mc.fecha_movimiento (aprovecha idx_mov_caja_fecha)
CREATE OR REPLACE VIEW vw_bi_arqueo_caja AS
WITH granularidades AS (
    SELECT unnest(ARRAY['DIA', 'SEMANA', 'MES']) AS granularidad
)
SELECT
    g.granularidad,
    CASE g.granularidad
        WHEN 'DIA' THEN DATE_TRUNC('day', mc.fecha_movimiento)::DATE
        WHEN 'SEMANA' THEN DATE_TRUNC('week', mc.fecha_movimiento)::DATE
        WHEN 'MES' THEN DATE_TRUNC('month', mc.fecha_movimiento)::DATE
    END AS periodo,
    mc.metodo_pago,
    COUNT(mc.id) AS cantidad_movimientos,
    COALESCE(SUM(mc.monto) FILTER (WHERE mc.tipo_movimiento = 'INGRESO'), 0)::NUMERIC(14, 2) AS total_ingresos,
    COALESCE(SUM(mc.monto) FILTER (WHERE mc.tipo_movimiento = 'EGRESO'), 0)::NUMERIC(14, 2) AS total_egresos,
    (COALESCE(SUM(mc.monto) FILTER (WHERE mc.tipo_movimiento = 'INGRESO'), 0)
        - COALESCE(SUM(mc.monto) FILTER (WHERE mc.tipo_movimiento = 'EGRESO'), 0))::NUMERIC(14, 2) AS saldo_neto
FROM mov_caja mc
CROSS JOIN granularidades g
GROUP BY g.granularidad, periodo, mc.metodo_pago;


-- 8. Vista Consolidada de Conteo de Estados Operativos (Aislada a tablas S1–S3-T01b)
CREATE OR REPLACE VIEW vw_bi_conteo_estados AS
SELECT 'ORDEN_TRABAJO'::VARCHAR(30) AS entidad, estado, COUNT(*) AS cantidad
FROM orden_trabajo
GROUP BY estado
UNION ALL
SELECT 'PEDIDO_PROVEEDOR'::VARCHAR(30) AS entidad, estado, COUNT(*) AS cantidad
FROM pedido_proveedor
GROUP BY estado
UNION ALL
SELECT 'GARANTIA'::VARCHAR(30) AS entidad, estado_garantia AS estado, COUNT(*) AS cantidad
FROM garantia_orden
GROUP BY estado_garantia;

-- 9. Vista de Alertas de Stock Mínimo con Proveedor Principal Sugerido
CREATE OR REPLACE VIEW vw_bi_alertas_stock AS
SELECT
    p.id AS pieza_id,
    p.sku,
    p.nombre AS pieza_nombre,
    p.categoria,
    p.stock_actual,
    p.stock_minimo,
    GREATEST(p.stock_minimo - p.stock_actual, 0) AS unidades_faltantes,
    CASE
        WHEN p.stock_actual = 0 THEN 'AGOTADO'
        WHEN p.stock_actual <= p.stock_minimo THEN 'STOCK_BAJO'
        ELSE 'NORMAL'
    END AS nivel_alerta,
    pr.id AS proveedor_principal_id,
    pr.nombre AS proveedor_principal_nombre,
    pp.costo_pactado AS costo_reposicion_unitario,
    pr.tiempo_entrega_dias
FROM pieza p
LEFT JOIN pieza_proveedor pp
    ON pp.pieza_id = p.id
   AND pp.prioridad = 1
LEFT JOIN proveedor pr
    ON pr.id = pp.proveedor_id
   AND pr.activo IS TRUE
WHERE p.stock_actual <= p.stock_minimo
ORDER BY p.stock_actual ASC, (p.stock_minimo - p.stock_actual) DESC;



-- ============================================================================
-- SPRINT 3 - TAREA S3-T03 (SCRUM-32)
-- Tabla: tarea, consulta de empleado con menor carga y actualización de vista BI
-- ============================================================================

-- 1. Tabla de Tareas Operativas Diarias
CREATE TABLE IF NOT EXISTS tarea (
    id BIGSERIAL PRIMARY KEY,
    asignado_a_id BIGINT NOT NULL,
    creado_por_id BIGINT NOT NULL,
    reasignado_de_id BIGINT NULL,
    orden_id BIGINT NULL,
    titulo VARCHAR(120) NOT NULL,
    descripcion TEXT NULL,
    prioridad VARCHAR(15) NOT NULL DEFAULT 'MEDIA'
        CHECK (prioridad IN ('ALTA', 'MEDIA', 'BAJA')),
    estado VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE'
        CHECK (estado IN ('PENDIENTE', 'EN_PROCESO', 'COMPLETADA', 'CANCELADA')),
    fecha_programada DATE NOT NULL DEFAULT CURRENT_DATE,
    creado_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_tarea_asignado_a
        FOREIGN KEY (asignado_a_id) REFERENCES usuario(id) ON DELETE RESTRICT,
    CONSTRAINT fk_tarea_creado_por
        FOREIGN KEY (creado_por_id) REFERENCES usuario(id) ON DELETE RESTRICT,
    CONSTRAINT fk_tarea_reasignado_de
        FOREIGN KEY (reasignado_de_id) REFERENCES usuario(id) ON DELETE RESTRICT,
    CONSTRAINT fk_tarea_orden
        FOREIGN KEY (orden_id) REFERENCES orden_trabajo(id) ON DELETE SET NULL
);

-- Índices para bandeja "Mis Tareas", trazabilidad de transferencias y cálculo de carga diaria
CREATE INDEX IF NOT EXISTS idx_tarea_asignado_fecha_estado
    ON tarea(asignado_a_id, fecha_programada, estado);
CREATE INDEX IF NOT EXISTS idx_tarea_reasignado_de
    ON tarea(reasignado_de_id) WHERE reasignado_de_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_tarea_orden
    ON tarea(orden_id) WHERE orden_id IS NOT NULL;

-- Trigger de actualización de timestamp
DROP TRIGGER IF EXISTS trg_tarea_actualizado ON tarea;
CREATE TRIGGER trg_tarea_actualizado
    BEFORE UPDATE ON tarea
    FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

-- Trigger de auditoría automática
DROP TRIGGER IF EXISTS trg_audit_tarea ON tarea;
CREATE TRIGGER trg_audit_tarea
    AFTER INSERT OR UPDATE OR DELETE ON tarea
    FOR EACH ROW EXECUTE FUNCTION fn_audit_log_generico();

-- 2. Función SQL: Obtener empleado activo con menor carga laboral del día (HU-11 / HU-12)
CREATE OR REPLACE FUNCTION fn_obtener_empleado_menor_carga(
    p_fecha DATE DEFAULT CURRENT_DATE,
    p_rol VARCHAR(50) DEFAULT 'MECANICO',
    p_excluir_usuario_id BIGINT DEFAULT NULL
) RETURNS TABLE (
    usuario_id BIGINT,
    nombre VARCHAR(100),
    rol VARCHAR(50),
    tareas_activas_dia BIGINT,
    ordenes_activas BIGINT,
    carga_total BIGINT
) AS $$
BEGIN
    RETURN QUERY
    SELECT
        u.id AS usuario_id,
        u.nombre,
        u.rol,
        COUNT(DISTINCT t.id) AS tareas_activas_dia,
        COUNT(DISTINCT ot.id) AS ordenes_activas,
        (COUNT(DISTINCT t.id) + COUNT(DISTINCT ot.id)) AS carga_total
    FROM usuario u
    LEFT JOIN tarea t
        ON t.asignado_a_id = u.id
       AND t.fecha_programada = p_fecha
       AND t.estado IN ('PENDIENTE', 'EN_PROCESO')
    LEFT JOIN orden_trabajo ot
        ON ot.mecanico_asignado_id = u.id
       AND ot.estado IN ('DIAGNOSTICO', 'PENDIENTE', 'EN_PROCESO')
    WHERE u.activo IS TRUE
      AND (p_rol IS NULL OR u.rol = p_rol)
      AND (p_excluir_usuario_id IS NULL OR u.id <> p_excluir_usuario_id)
    GROUP BY u.id, u.nombre, u.rol
    ORDER BY carga_total ASC, tareas_activas_dia ASC, u.id ASC;
END;
$$ LANGUAGE plpgsql;

-- 3. Actualizar vista BI de estados incluyendo la entidad TAREA
CREATE OR REPLACE VIEW vw_bi_conteo_estados AS
SELECT 'ORDEN_TRABAJO'::VARCHAR(30) AS entidad, estado, COUNT(*) AS cantidad
FROM orden_trabajo
GROUP BY estado
UNION ALL
SELECT 'PEDIDO_PROVEEDOR'::VARCHAR(30) AS entidad, estado, COUNT(*) AS cantidad
FROM pedido_proveedor
GROUP BY estado
UNION ALL
SELECT 'GARANTIA'::VARCHAR(30) AS entidad, estado_garantia AS estado, COUNT(*) AS cantidad
FROM garantia_orden
GROUP BY estado_garantia
UNION ALL
SELECT 'TAREA'::VARCHAR(30) AS entidad, estado, COUNT(*) AS cantidad
FROM tarea
GROUP BY estado;

-- ============================================================================
-- MIGRACIÓN ADITIVA PRE-DESPLIEGUE (CIERRE BRECHAS MATRIZ UI - API - BD v2.0)
-- Compatible con spring.jpa.hibernate.ddl-auto=validate
-- ============================================================================

-- 1. Brechas #1 y #2: Contacto y nómina en usuario
ALTER TABLE usuario
    ADD COLUMN IF NOT EXISTS correo VARCHAR(120) NULL,
    ADD COLUMN IF NOT EXISTS cedula VARCHAR(30) NULL,
    ADD COLUMN IF NOT EXISTS telefono VARCHAR(30) NULL,
    ADD COLUMN IF NOT EXISTS horas_laborales_sem INT NOT NULL DEFAULT 48,
    ADD COLUMN IF NOT EXISTS cargo VARCHAR(80) NULL,
    ADD COLUMN IF NOT EXISTS especialidad VARCHAR(80) NULL;

DROP INDEX IF EXISTS uq_usuario_correo;
CREATE UNIQUE INDEX IF NOT EXISTS uq_usuario_correo_ci
    ON usuario (LOWER(correo))
    WHERE correo IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_usuario_cedula
    ON usuario(cedula) WHERE cedula IS NOT NULL;

-- 2. Brecha #3: Imagen, stock máximo y sistema técnico en pieza (categoria intacta)
ALTER TABLE pieza
    ADD COLUMN IF NOT EXISTS imagen_url TEXT NULL,
    ADD COLUMN IF NOT EXISTS stock_maximo INT NULL,
    ADD COLUMN IF NOT EXISTS sistema VARCHAR(40) NOT NULL DEFAULT 'GENERAL';

ALTER TABLE pieza DROP CONSTRAINT IF EXISTS chk_pieza_sistema;
ALTER TABLE pieza
    ADD CONSTRAINT chk_pieza_sistema
    CHECK (sistema IN ('GENERAL', 'TRANSMISION', 'FILTROS', 'FRENOS', 'LUBRICANTES', 'ENCENDIDO'));

ALTER TABLE pieza DROP CONSTRAINT IF EXISTS chk_pieza_stock_maximo;
ALTER TABLE pieza
    ADD CONSTRAINT chk_pieza_stock_maximo
    CHECK (stock_maximo IS NULL OR stock_maximo >= stock_minimo);

-- ============================================================================
-- AJUSTE CRONÓMETRO ORDEN_TRABAJO — Precisión en segundos (PR #57)
-- 100 % aditivo y compatible con spring.jpa.hibernate.ddl-auto=validate
-- ============================================================================
-- 3. Brecha #6: Prioridad, kilometraje y cronómetro real en orden_trabajo
ALTER TABLE orden_trabajo
    ADD COLUMN IF NOT EXISTS prioridad VARCHAR(15) NOT NULL DEFAULT 'MEDIA',
    ADD COLUMN IF NOT EXISTS kilometraje_ingreso INT NULL,
    ADD COLUMN IF NOT EXISTS tiempo_trabajado_min INT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS tiempo_trabajado_seg INT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS cronometro_activo BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS cronometro_inicio_at TIMESTAMP NULL;

ALTER TABLE orden_trabajo DROP CONSTRAINT IF EXISTS chk_ot_prioridad;
ALTER TABLE orden_trabajo
    ADD CONSTRAINT chk_ot_prioridad
    CHECK (prioridad IN ('ALTA', 'MEDIA', 'BAJA'));

ALTER TABLE orden_trabajo DROP CONSTRAINT IF EXISTS chk_ot_tiempo_trabajado;
ALTER TABLE orden_trabajo
    ADD CONSTRAINT chk_ot_tiempo_trabajado
    CHECK (tiempo_trabajado_min >= 0);

ALTER TABLE orden_trabajo DROP CONSTRAINT IF EXISTS chk_ot_tiempo_trabajado_seg;
ALTER TABLE orden_trabajo
    ADD CONSTRAINT chk_ot_tiempo_trabajado_seg
    CHECK (tiempo_trabajado_seg >= 0);

-- 4. Brecha #8: Urgencia en solicitudes de repuestos (detalle_orden)
ALTER TABLE detalle_orden
    ADD COLUMN IF NOT EXISTS urgencia VARCHAR(10) NOT NULL DEFAULT 'MEDIA';

ALTER TABLE detalle_orden DROP CONSTRAINT IF EXISTS chk_detalle_orden_urgencia;
ALTER TABLE detalle_orden
    ADD CONSTRAINT chk_detalle_orden_urgencia
    CHECK (urgencia IN ('BAJA', 'MEDIA', 'ALTA'));


-- 6. Brecha #4: Ampliar granularidad de vistas BI a TRIMESTRE y ANIO
CREATE OR REPLACE VIEW vw_bi_ingresos_pnl AS
WITH granularidades AS (
    SELECT unnest(ARRAY['DIA', 'SEMANA', 'MES', 'TRIMESTRE', 'ANIO']) AS granularidad
),
ingresos_ot AS (
    SELECT
        g.granularidad,
        CASE g.granularidad
            WHEN 'DIA' THEN DATE_TRUNC('day', p.fecha_pago)::DATE
            WHEN 'SEMANA' THEN DATE_TRUNC('week', p.fecha_pago)::DATE
            WHEN 'MES' THEN DATE_TRUNC('month', p.fecha_pago)::DATE
            WHEN 'TRIMESTRE' THEN DATE_TRUNC('quarter', p.fecha_pago)::DATE
            WHEN 'ANIO' THEN DATE_TRUNC('year', p.fecha_pago)::DATE
        END AS periodo,
        COUNT(DISTINCT p.orden_id) AS cantidad_ordenes_pagadas,
        COALESCE(SUM(p.monto), 0)::NUMERIC(14, 2) AS ingresos_taller
    FROM pago p
    CROSS JOIN granularidades g
    WHERE p.orden_id IS NOT NULL
    GROUP BY g.granularidad, periodo
),
ingresos_mostrador AS (
    SELECT
        g.granularidad,
        CASE g.granularidad
            WHEN 'DIA' THEN DATE_TRUNC('day', p.fecha_pago)::DATE
            WHEN 'SEMANA' THEN DATE_TRUNC('week', p.fecha_pago)::DATE
            WHEN 'MES' THEN DATE_TRUNC('month', p.fecha_pago)::DATE
            WHEN 'TRIMESTRE' THEN DATE_TRUNC('quarter', p.fecha_pago)::DATE
            WHEN 'ANIO' THEN DATE_TRUNC('year', p.fecha_pago)::DATE
        END AS periodo,
        COUNT(DISTINCT p.venta_id) AS cantidad_ventas_mostrador,
        COALESCE(SUM(p.monto), 0)::NUMERIC(14, 2) AS ingresos_mostrador
    FROM pago p
    CROSS JOIN granularidades g
    WHERE p.venta_id IS NOT NULL
    GROUP BY g.granularidad, periodo
),
costos_abastecimiento AS (
    SELECT
        g.granularidad,
        CASE g.granularidad
            WHEN 'DIA' THEN DATE_TRUNC('day', COALESCE(pp.fecha_entrega_real, pp.fecha_pedido))::DATE
            WHEN 'SEMANA' THEN DATE_TRUNC('week', COALESCE(pp.fecha_entrega_real, pp.fecha_pedido))::DATE
            WHEN 'MES' THEN DATE_TRUNC('month', COALESCE(pp.fecha_entrega_real, pp.fecha_pedido))::DATE
            WHEN 'TRIMESTRE' THEN DATE_TRUNC('quarter', COALESCE(pp.fecha_entrega_real, pp.fecha_pedido))::DATE
            WHEN 'ANIO' THEN DATE_TRUNC('year', COALESCE(pp.fecha_entrega_real, pp.fecha_pedido))::DATE
        END AS periodo,
        COALESCE(SUM(pp.total_costo), 0)::NUMERIC(14, 2) AS egresos_compras_proveedor
    FROM pedido_proveedor pp
    CROSS JOIN granularidades g
    WHERE pp.estado = 'RECIBIDO'
    GROUP BY g.granularidad, periodo
),
periodos_base AS (
    SELECT granularidad, periodo FROM ingresos_ot
    UNION
    SELECT granularidad, periodo FROM ingresos_mostrador
    UNION
    SELECT granularidad, periodo FROM costos_abastecimiento
)
SELECT
    pb.granularidad,
    pb.periodo,
    COALESCE(iot.cantidad_ordenes_pagadas, 0) AS cantidad_ordenes_pagadas,
    COALESCE(im.cantidad_ventas_mostrador, 0) AS cantidad_ventas_mostrador,
    COALESCE(iot.ingresos_taller, 0.00) AS ingresos_taller,
    COALESCE(im.ingresos_mostrador, 0.00) AS ingresos_mostrador,
    (COALESCE(iot.ingresos_taller, 0.00) + COALESCE(im.ingresos_mostrador, 0.00))::NUMERIC(14, 2) AS ingresos_totales,
    COALESCE(ca.egresos_compras_proveedor, 0.00) AS egresos_compras_proveedor,
    ((COALESCE(iot.ingresos_taller, 0.00) + COALESCE(im.ingresos_mostrador, 0.00))
        - COALESCE(ca.egresos_compras_proveedor, 0.00))::NUMERIC(14, 2) AS margen_operativo_neto
FROM periodos_base pb
LEFT JOIN ingresos_ot iot ON iot.granularidad = pb.granularidad AND iot.periodo = pb.periodo
LEFT JOIN ingresos_mostrador im ON im.granularidad = pb.granularidad AND im.periodo = pb.periodo
LEFT JOIN costos_abastecimiento ca ON ca.granularidad = pb.granularidad AND ca.periodo = pb.periodo;

CREATE OR REPLACE VIEW vw_bi_ventas_vendedor AS
WITH granularidades AS (
    SELECT unnest(ARRAY['DIA', 'SEMANA', 'MES', 'TRIMESTRE', 'ANIO']) AS granularidad
),
operaciones_vendedor AS (
    SELECT
        vm.vendedor_id,
        'MOSTRADOR'::VARCHAR(20) AS canal,
        vm.total AS monto,
        vm.fecha_venta AS fecha
    FROM venta_mostrador vm
    WHERE vm.estado = 'COMPLETADA'
    UNION ALL
    SELECT
        ot.vendedor_id,
        'TALLER'::VARCHAR(20) AS canal,
        ot.total_orden AS monto,
        ot.creado_at AS fecha
    FROM orden_trabajo ot
    WHERE ot.vendedor_id IS NOT NULL
      AND ot.estado IN ('FINALIZADA', 'ENTREGADA')
)
SELECT
    g.granularidad,
    CASE g.granularidad
        WHEN 'DIA' THEN DATE_TRUNC('day', ov.fecha)::DATE
        WHEN 'SEMANA' THEN DATE_TRUNC('week', ov.fecha)::DATE
        WHEN 'MES' THEN DATE_TRUNC('month', ov.fecha)::DATE
        WHEN 'TRIMESTRE' THEN DATE_TRUNC('quarter', ov.fecha)::DATE
        WHEN 'ANIO' THEN DATE_TRUNC('year', ov.fecha)::DATE
    END AS periodo,
    u.id AS vendedor_id,
    u.nombre AS vendedor_nombre,
    COUNT(*) AS total_operaciones,
    COUNT(*) FILTER (WHERE ov.canal = 'MOSTRADOR') AS operaciones_mostrador,
    COUNT(*) FILTER (WHERE ov.canal = 'TALLER') AS operaciones_taller,
    COALESCE(SUM(ov.monto), 0)::NUMERIC(14, 2) AS monto_total_vendido,
    COALESCE(AVG(ov.monto), 0)::NUMERIC(14, 2) AS ticket_promedio
FROM operaciones_vendedor ov
JOIN usuario u ON u.id = ov.vendedor_id
CROSS JOIN granularidades g
GROUP BY g.granularidad, periodo, u.id, u.nombre;

CREATE OR REPLACE VIEW vw_bi_top_piezas AS
WITH granularidades AS (
    SELECT unnest(ARRAY['DIA', 'SEMANA', 'MES', 'TRIMESTRE', 'ANIO']) AS granularidad
),
movimientos_piezas AS (
    SELECT
        dv.pieza_id,
        dv.cantidad,
        dv.subtotal AS monto,
        vm.fecha_venta AS fecha
    FROM detalle_venta dv
    JOIN venta_mostrador vm ON vm.id = dv.venta_id
    WHERE vm.estado = 'COMPLETADA'
    UNION ALL
    SELECT
        do2.pieza_id,
        do2.cantidad,
        CASE WHEN do2.cubierto_por_garantia THEN 0 ELSE (do2.cantidad * COALESCE(do2.precio_unitario_historico, 0)) END AS monto,
        do2.creado_at AS fecha
    FROM detalle_orden do2
    JOIN orden_trabajo ot ON ot.id = do2.orden_id
    WHERE do2.estado_solicitud = 'APROBADA'
      AND ot.estado <> 'CANCELADA'
),
agregado AS (
    SELECT
        g.granularidad,
        CASE g.granularidad
            WHEN 'DIA' THEN DATE_TRUNC('day', mp.fecha)::DATE
            WHEN 'SEMANA' THEN DATE_TRUNC('week', mp.fecha)::DATE
            WHEN 'MES' THEN DATE_TRUNC('month', mp.fecha)::DATE
            WHEN 'TRIMESTRE' THEN DATE_TRUNC('quarter', mp.fecha)::DATE
            WHEN 'ANIO' THEN DATE_TRUNC('year', mp.fecha)::DATE
        END AS periodo,
        p.id AS pieza_id,
        p.sku,
        p.nombre AS pieza_nombre,
        p.categoria,
        SUM(mp.cantidad) AS total_unidades,
        COALESCE(SUM(mp.monto), 0)::NUMERIC(14, 2) AS total_facturado
    FROM movimientos_piezas mp
    JOIN pieza p ON p.id = mp.pieza_id
    CROSS JOIN granularidades g
    GROUP BY g.granularidad, periodo, p.id, p.sku, p.nombre, p.categoria
)
SELECT
    granularidad,
    periodo,
    DENSE_RANK() OVER (PARTITION BY granularidad, periodo ORDER BY total_unidades DESC, total_facturado DESC) AS ranking,
    pieza_id,
    sku,
    pieza_nombre,
    categoria,
    total_unidades,
    total_facturado
FROM agregado;

CREATE OR REPLACE VIEW vw_bi_tasa_garantias AS
WITH granularidades AS (
    SELECT unnest(ARRAY['DIA', 'SEMANA', 'MES', 'TRIMESTRE', 'ANIO']) AS granularidad
)
SELECT
    g.granularidad,
    CASE g.granularidad
        WHEN 'DIA' THEN DATE_TRUNC('day', go2.creado_at)::DATE
        WHEN 'SEMANA' THEN DATE_TRUNC('week', go2.creado_at)::DATE
        WHEN 'MES' THEN DATE_TRUNC('month', go2.creado_at)::DATE
        WHEN 'TRIMESTRE' THEN DATE_TRUNC('quarter', go2.creado_at)::DATE
        WHEN 'ANIO' THEN DATE_TRUNC('year', go2.creado_at)::DATE
    END AS periodo,
    COUNT(go2.id) AS total_garantias_emitidas,
    COUNT(go2.id) FILTER (WHERE go2.estado_garantia = 'VIGENTE' AND go2.fecha_vencimiento >= CURRENT_DATE) AS garantias_activas,
    COUNT(go2.id) FILTER (WHERE go2.estado_garantia = 'VENCIDA' OR (go2.estado_garantia = 'VIGENTE' AND go2.fecha_vencimiento < CURRENT_DATE)) AS garantias_vencidas,
    COUNT(go2.id) FILTER (WHERE go2.estado_garantia = 'RECLAMADA') AS garantias_reclamadas,
    COUNT(go2.id) FILTER (WHERE go2.estado_garantia = 'ANULADA_POR_MANIPULACION') AS garantias_anuladas,
    ROUND(
        (COUNT(go2.id) FILTER (WHERE go2.estado_garantia = 'RECLAMADA')::NUMERIC / NULLIF(COUNT(go2.id), 0)) * 100,
        2
    ) AS tasa_reclamo_porcentaje
FROM garantia_orden go2
CROSS JOIN granularidades g
GROUP BY g.granularidad, periodo;

CREATE OR REPLACE VIEW vw_bi_arqueo_caja AS
WITH granularidades AS (
    SELECT unnest(ARRAY['DIA', 'SEMANA', 'MES', 'TRIMESTRE', 'ANIO']) AS granularidad
)
SELECT
    g.granularidad,
    CASE g.granularidad
        WHEN 'DIA' THEN DATE_TRUNC('day', mc.fecha_movimiento)::DATE
        WHEN 'SEMANA' THEN DATE_TRUNC('week', mc.fecha_movimiento)::DATE
        WHEN 'MES' THEN DATE_TRUNC('month', mc.fecha_movimiento)::DATE
        WHEN 'TRIMESTRE' THEN DATE_TRUNC('quarter', mc.fecha_movimiento)::DATE
        WHEN 'ANIO' THEN DATE_TRUNC('year', mc.fecha_movimiento)::DATE
    END AS periodo,
    mc.metodo_pago,
    COUNT(mc.id) AS cantidad_movimientos,
    COALESCE(SUM(mc.monto) FILTER (WHERE mc.tipo_movimiento = 'INGRESO'), 0)::NUMERIC(14, 2) AS total_ingresos,
    COALESCE(SUM(mc.monto) FILTER (WHERE mc.tipo_movimiento = 'EGRESO'), 0)::NUMERIC(14, 2) AS total_egresos,
    (COALESCE(SUM(mc.monto) FILTER (WHERE mc.tipo_movimiento = 'INGRESO'), 0)
        - COALESCE(SUM(mc.monto) FILTER (WHERE mc.tipo_movimiento = 'EGRESO'), 0))::NUMERIC(14, 2) AS saldo_neto
FROM mov_caja mc
CROSS JOIN granularidades g
GROUP BY g.granularidad, periodo, mc.metodo_pago;

-- 7. Brecha #12: Añadir ritmo_compra_semanal a vw_bi_alertas_stock
CREATE OR REPLACE VIEW vw_bi_alertas_stock AS
SELECT
    p.id AS pieza_id,
    p.sku,
    p.nombre AS pieza_nombre,
    p.categoria,
    p.stock_actual,
    p.stock_minimo,
    GREATEST(p.stock_minimo - p.stock_actual, 0) AS unidades_faltantes,
    CASE
        WHEN p.stock_actual = 0 THEN 'AGOTADO'
        WHEN p.stock_actual <= p.stock_minimo THEN 'STOCK_BAJO'
        ELSE 'NORMAL'
    END AS nivel_alerta,
    pr.id AS proveedor_principal_id,
    pr.nombre AS proveedor_principal_nombre,
    pp.costo_pactado AS costo_reposicion_unitario,
    pr.tiempo_entrega_dias,
    COALESCE((
        SELECT ROUND(SUM(mi.cantidad) / 4.0, 1)
        FROM movimiento_inventario mi
        WHERE mi.pieza_id = p.id
          AND mi.tipo_movimiento = 'Salida'
          AND mi.creado_at >= CURRENT_TIMESTAMP - INTERVAL '28 days'
    ), 0.0) AS ritmo_compra_semanal
FROM pieza p
LEFT JOIN pieza_proveedor pp
    ON pp.pieza_id = p.id
   AND pp.prioridad = 1
LEFT JOIN proveedor pr
    ON pr.id = pp.proveedor_id
   AND pr.activo IS TRUE
WHERE p.stock_actual <= p.stock_minimo
ORDER BY p.stock_actual ASC, (p.stock_minimo - p.stock_actual) DESC;



-- ============================================================================
-- MÓDULO DE CITAS (F2 - P1)
-- Tabla: cita (migración aditiva compatible con ddl-auto=validate)
-- ============================================================================

CREATE TABLE IF NOT EXISTS cita (
    id BIGSERIAL PRIMARY KEY,
    cliente_id BIGINT NOT NULL,
    vehiculo_id BIGINT NULL,
    cliente_nombre VARCHAR(120) NOT NULL,
    fecha DATE NOT NULL,
    hora TIME WITHOUT TIME ZONE NOT NULL,
    moto VARCHAR(120) NOT NULL,
    placa VARCHAR(20) NOT NULL,
    estado VARCHAR(20) NOT NULL DEFAULT 'PROGRAMADA'
        CONSTRAINT chk_cita_estado
        CHECK (estado IN ('PROGRAMADA', 'CONFIRMADA', 'EN_ATENCION', 'COMPLETADA', 'CANCELADA')),
    observaciones TEXT NULL,
    creado_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    actualizado_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_cita_cliente
        FOREIGN KEY (cliente_id) REFERENCES cliente(id) ON DELETE RESTRICT,
    CONSTRAINT fk_cita_vehiculo
        FOREIGN KEY (vehiculo_id) REFERENCES vehiculo(id) ON DELETE RESTRICT
);

-- Índices para agenda, consultas por cliente/vehículo y placa (sin UNIQUE en fecha+hora)
CREATE INDEX IF NOT EXISTS idx_cita_fecha_hora ON cita(fecha, hora);
CREATE INDEX IF NOT EXISTS idx_cita_cliente ON cita(cliente_id);
CREATE INDEX IF NOT EXISTS idx_cita_vehiculo ON cita(vehiculo_id) WHERE vehiculo_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_cita_placa ON cita(placa);
CREATE UNIQUE INDEX IF NOT EXISTS uq_cita_activa_placa_fecha_hora
    ON cita (UPPER(placa), fecha, hora)
    WHERE estado <> 'CANCELADA';
-- Trigger de actualización automática de actualizado_at
DROP TRIGGER IF EXISTS trg_cita_actualizado_at ON cita;
CREATE TRIGGER trg_cita_actualizado_at
    BEFORE UPDATE ON cita
    FOR EACH ROW EXECUTE FUNCTION actualizar_timestamp();

-- Trigger de auditoría automática hacia registro_auditoria
DROP TRIGGER IF EXISTS trg_audit_cita ON cita;
CREATE TRIGGER trg_audit_cita
    AFTER INSERT OR UPDATE OR DELETE ON cita
    FOR EACH ROW EXECUTE FUNCTION fn_audit_log_generico();





-- ============================================================================
-- DATOS SEMILLA SOUL MOTORS
-- SPRINT 4 - TAREA S4-T01 (SCRUM-46)
-- ============================================================================
BEGIN;

-- 1. Usuarios
INSERT INTO usuario (nombre, rol, username, password, activo, correo, cedula, telefono, horas_laborales_sem, cargo, especialidad) VALUES
('Admin General', 'ADMINISTRADOR', 'admin', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'admin@soulmotors.co', '1000000001', '3001000001', 48, 'Administrador General', 'Gestión Integral y Operaciones'),
('Mecánico Juan', 'MECANICO', 'empleado1', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'mecanico1@soulmotors.co', '1000000002', '3001000002', 48, 'Técnico Mecánico Senior', 'Motor, Frenos y Transmisión'),
('Gerente General', 'GERENTE', 'gerente1', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'gerente@soulmotors.co', '1000000003', '3001000003', 40, 'Gerente General', 'Dirección Estratégica y BI'),
('Vendedor Mostrador', 'VENDEDOR', 'vendedor1', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'vendedor@soulmotors.co', '1000000004', '3001000004', 48, 'Asesor Comercial y Caja', 'Ventas Mostrador y Recepción'),
('Mecánico Andrés Morales', 'MECANICO', 'empleado2', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'mecanico2@soulmotors.co', '1000000005', '3001000005', 48, 'Técnico Mecánico Especialista', 'Electricidad, Inyección y Garantías'),
('Asesora Laura Gómez', 'VENDEDOR', 'vendedor2', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'vendedor2@soulmotors.co', '1000000006', '3001000006', 44, 'Asesora de Repuestos', 'Mostrador y Atención al Cliente'),
('Admin Paola Rincón', 'ADMINISTRADOR', 'admin2', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'admin2@soulmotors.co', '1000000007', '3001000007', 48, 'Administradora de Inventario', 'Compras y Proveedores'),
('Admin Sergio Duarte', 'ADMINISTRADOR', 'admin3', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'admin3@soulmotors.co', '1000000008', '3001000008', 44, 'Coordinador de Taller', 'Programación de Órdenes'),
('Gerente Marcela Torres', 'GERENTE', 'gerente2', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'gerente2@soulmotors.co', '1000000009', '3001000009', 40, 'Gerente Comercial', 'Ventas y Mercadeo'),
('Gerente Ricardo Peña', 'GERENTE', 'gerente3', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'gerente3@soulmotors.co', '1000000010', '3001000010', 40, 'Gerente Financiero', 'Caja y Rentabilidad'),
('Mecánico Felipe Rojas', 'MECANICO', 'empleado3', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'mecanico3@soulmotors.co', '1000000011', '3001000011', 48, 'Técnico Mecánico', 'Frenos y Suspensión'),
('Mecánico Camilo Herrera', 'MECANICO', 'empleado4', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'mecanico4@soulmotors.co', '1000000012', '3001000012', 48, 'Técnico Mecánico', 'Transmisión y Clutch'),
('Mecánica Diana Suárez', 'MECANICO', 'empleado5', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'mecanico5@soulmotors.co', '1000000013', '3001000013', 44, 'Técnica Electricista', 'Sistema Eléctrico'),
('Mecánico Óscar Medina', 'MECANICO', 'empleado6', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'mecanico6@soulmotors.co', '1000000014', '3001000014', 48, 'Técnico Mecánico', 'Motor y Lubricación'),
('Asesor Kevin Cárdenas', 'VENDEDOR', 'vendedor3', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'vendedor3@soulmotors.co', '1000000015', '3001000015', 48, 'Asesor Comercial', 'Accesorios'),
('Asesora Valentina Mora', 'VENDEDOR', 'vendedor4', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'vendedor4@soulmotors.co', '1000000016', '3001000016', 48, 'Asesora Comercial y Caja', 'Ventas Mostrador'),
('Asesor Brayan Quintero', 'VENDEDOR', 'vendedor5', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'vendedor5@soulmotors.co', '1000000017', '3001000017', 44, 'Asesor de Repuestos', 'Mostrador'),
('Asesora Natalia Ríos', 'VENDEDOR', 'vendedor6', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe', TRUE, 'vendedor6@soulmotors.co', '1000000018', '3001000018', 40, 'Asesora de Recepción', 'Recepción de Vehículos')
ON CONFLICT (username) DO UPDATE SET
    nombre = EXCLUDED.nombre, correo = EXCLUDED.correo, cedula = EXCLUDED.cedula, telefono = EXCLUDED.telefono,
    horas_laborales_sem = EXCLUDED.horas_laborales_sem, cargo = EXCLUDED.cargo, especialidad = EXCLUDED.especialidad;

-- 2. Clientes
INSERT INTO cliente (documento, nombre, telefono) VALUES
('10101010', 'Carlos Pérez', '3001234567'),
('10203040', 'María Fernanda Ruiz', '3112345678'),
('10304050', 'Andrés Felipe Castro', '3153456789'),
('10405060', 'Daniela Vargas', '3204567890'),
('10506070', 'Julián Ospina', '3015678901'),
('10607080', 'Sofía Ramírez', '3186789012'),
('10708090', 'Jorge Iván Salazar', '3007890123'),
('10809010', 'Luisa Fernanda Cano', '3128901234'),
('10901020', 'Mauricio Beltrán', '3139012345'),
('11002030', 'Carolina Pineda', '3140123456'),
('11103040', 'Esteban Arango', '3161234560'),
('11204050', 'Paula Andrea Nieto', '3172345601'),
('11305060', 'Hernán Díaz', '3193456012'),
('11406070', 'Yuliana Castaño', '3214560123'),
('11507080', 'Sebastián Montoya', '3225601234'),
('11608090', 'Adriana Velásquez', '3236012345'),
('11709010', 'Nicolás Guerrero', '3047123456'),
('11801020', 'Ximena Palacios', '3058234567')
ON CONFLICT (documento) DO NOTHING;

-- 3. Vehículos
INSERT INTO vehiculo (cliente_id, placa, marca, modelo)
SELECT c.id, v.placa, v.marca, v.modelo
FROM (VALUES
    ('10101010', 'AAA123', 'Yamaha', 'FZ25'),
    ('10101010', 'BBB456', 'Bajaj', 'Pulsar NS200'),
    ('10203040', 'CCC789', 'Honda', 'CB190R'),
    ('10304050', 'DDD321', 'Suzuki', 'Gixxer 150'),
    ('10405060', 'EEE654', 'Bajaj', 'Pulsar 135'),
    ('10506070', 'FFF987', 'Suzuki', 'GN 125'),
    ('10607080', 'GGG147', 'AKT', 'NKD 125'),
    ('10708090', 'HJK12D', 'Bajaj', 'Boxer CT100'),
    ('10809010', 'KLM34E', 'Yamaha', 'BWS 125'),
    ('10901020', 'MNP56F', 'Bajaj', 'Pulsar NS150'),
    ('11002030', 'PQR78C', 'Honda', 'CB125F'),
    ('11103040', 'RST90D', 'Yamaha', 'FZ 2.0'),
    ('11204050', 'TUV21E', 'TVS', 'Apache RTR 160'),
    ('11305060', 'VWX43F', 'AKT', 'TT 150'),
    ('11406070', 'XYZ65G', 'Yamaha', 'XTZ 125'),
    ('11507080', 'BCD87C', 'Bajaj', 'Discover 125'),
    ('11608090', 'DFG09D', 'Honda', 'XR150L'),
    ('11709010', 'FGH32E', 'Yamaha', 'N-Max 155'),
    ('11801020', 'JKL54F', 'Bajaj', 'Pulsar 180'),
    ('10203040', 'LMN76G', 'AKT', 'Dynamic 125'),
    ('10304050', 'NPQ98C', 'Bajaj', 'Boxer CT100'),
    ('10607080', 'TLO38G', 'AKT', 'NKD 125')
) AS v(documento, placa, marca, modelo)
JOIN cliente c ON c.documento = v.documento
ON CONFLICT (placa) DO NOTHING;

-- 4. Proveedores
INSERT INTO proveedor (nit, nombre, telefono, email, direccion, tiempo_entrega_dias, activo) VALUES
('900123456-1', 'Distribuidora Motopartes S.A.S.', '3105550200', 'ventas@motopartes.com', 'Calle 13 # 24-50, Bogotá', 2, TRUE),
('800987654-2', 'Importadora Yamaha & Racing', '3105550201', 'pedidos@yamaharacing.co', 'Av. Boyacá # 68-12, Bogotá', 0, TRUE),
('901456789-3', 'Repuestos Andinos del Sur', '3105550202', 'despachos@andinosmotos.co', 'Cra. 30 # 19-40, Bogotá', 3, TRUE),
('900777888-4', 'Lubricantes & Filtros Express', '3105550203', 'comercial@lubriexpress.co', 'Calle 80 # 69-15, Bogotá', 1, TRUE),
('800111222-5', 'Accesorios MotoPro Ltda.', '3105550204', 'contacto@motoproltda.co', 'Av. Primera de Mayo # 38', 5, FALSE),
('901222333-6', 'Frenos y Transmisiones del Valle', '3105550205', 'ventas@frenosvalle.co', 'Calle 15 # 8-22, Cali', 4, TRUE),
('901333444-7', 'Eléctricos Moto Antioquia', '3105550206', 'pedidos@electromoto.co', 'Cra. 52 # 44-10, Medellín', 3, TRUE),
('901444555-8', 'Llantas y Rines La Sabana', '3105550207', 'comercial@llantassabana.co', 'Calle 6 # 31-18, Bogotá', 2, TRUE),
('901555666-9', 'Cascos y Lujos El Piloto', '3105550208', 'ventas@elpiloto.co', 'Cra. 15 # 12-60, Bogotá', 2, TRUE),
('901666777-0', 'Importaciones Rueda Libre', '3105550209', 'compras@ruedalibre.co', 'Calle 45 # 21-33, Bucaramanga', 5, TRUE),
('901777888-1', 'Partes de Motor Cafeteras', '3105550210', 'ventas@motorcafetero.co', 'Av. Santander # 59-20, Manizales', 4, TRUE),
('901888999-2', 'Suministros Moto Caribe', '3105550211', 'pedidos@motocaribe.co', 'Cra. 43 # 72-90, Barranquilla', 6, TRUE),
('901999000-3', 'Central de Empaques y Retenes', '3105550212', 'ventas@empaquescentral.co', 'Calle 17 # 27-05, Bogotá', 1, TRUE),
('900888111-4', 'Distrimotos del Llano', '3105550213', 'contacto@distrillano.co', 'Cra. 33 # 38-15, Villavicencio', 4, FALSE),
('900999222-5', 'Mayorista Dos Ruedas', '3105550214', 'ventas@dosruedas.co', 'Calle 20 # 5-48, Pereira', 3, FALSE)
ON CONFLICT (nit) DO UPDATE SET nombre = EXCLUDED.nombre, tiempo_entrega_dias = EXCLUDED.tiempo_entrega_dias, activo = EXCLUDED.activo;

-- 5. Piezas (el stock indicado es el inicial; las operaciones de abajo lo mueven sin resetearse en re-ejecuciones)
INSERT INTO pieza (sku, nombre, categoria, precio_venta, stock_actual, stock_minimo, stock_maximo, sistema) VALUES
('REP-001', 'Pastillas de Freno GN 125', 'Repuesto', 12000.00, 15, 4, 30, 'FRENOS'),
('REP-002', 'Kit de Arrastre Pulsar 200 NS Revo', 'Repuesto', 110000.00, 1, 3, 19, 'TRANSMISION'),
('REP-003', 'Filtro de Aceite Pulsar 200 NS Bajaj', 'Repuesto', 15000.00, 2, 5, 20, 'FILTROS'),
('REP-004', 'Aceite 4T Motul 5000 20W-50', 'Repuesto', 40000.00, 23, 6, 33, 'LUBRICANTES'),
('REP-005', 'Bujía Punta Diamante GN / Pulsar', 'Repuesto', 40000.00, 2, 4, 16, 'ENCENDIDO'),
('REP-006', 'Disco de Freno Delantero Pulsar 180 / 135', 'Repuesto', 80000.00, 3, 3, 13, 'FRENOS'),
('REP-007', 'Filtro de Aire Espuma XTZ 125', 'Repuesto', 28000.00, 4, 2, 20, 'FILTROS'),
('REP-008', 'Bobina de Alta Pulsar 135 Bajaj', 'Repuesto', 60000.00, 0, 2, 30, 'ENCENDIDO'),
('REP-009', 'Líquido de Frenos DOT 4', 'Repuesto', 8000.00, 2, 4, 18, 'LUBRICANTES'),
('REP-010', 'Pastillas Traseras Pulsar 200 NS Endurance', 'Repuesto', 40000.00, 14, 3, 24, 'FRENOS'),
('REP-011', 'Bandas de Freno GN 125 / Pulsar / Discover', 'Repuesto', 20000.00, 15, 4, 25, 'FRENOS'),
('REP-012', 'Mordaza Delantera Pulsar 200 NS', 'Repuesto', 75000.00, 4, 2, 14, 'FRENOS'),
('REP-013', 'Guaya de Freno AKT 125 NKD', 'Repuesto', 20000.00, 9, 3, 19, 'FRENOS'),
('REP-014', 'Kit de Arrastre Pulsar 150 NS', 'Repuesto', 85000.00, 0, 3, 22, 'TRANSMISION'),
('REP-015', 'Cadena 428 Dorada 140L', 'Repuesto', 60000.00, 10, 3, 20, 'TRANSMISION'),
('REP-016', 'Discos de Clutch con Separadores FZ16', 'Repuesto', 70000.00, 8, 2, 18, 'TRANSMISION'),
('REP-017', 'Filtro de Aceite Boxer / Discover Varroc', 'Repuesto', 12000.00, 18, 5, 28, 'FILTROS'),
('REP-018', 'Aceite Sintético Motul 7100', 'Repuesto', 70000.00, 0, 4, 23, 'LUBRICANTES'),
('REP-019', 'Lubricante de Cadena', 'Repuesto', 20000.00, 0, 5, 20, 'LUBRICANTES'),
('REP-020', 'CDI Pulsar 200 NS Varroc', 'Repuesto', 170000.00, 4, 2, 14, 'ENCENDIDO'),
('REP-021', 'Regulador Pulsar 135', 'Repuesto', 70000.00, 7, 2, 17, 'ENCENDIDO'),
('REP-022', 'Batería YTX5A-BS (BWS / NS 150)', 'Repuesto', 70000.00, 0, 3, 12, 'ENCENDIDO'),
('REP-023', 'Llanta 90/90-17 Duro', 'Repuesto', 150000.00, 9, 2, 19, 'GENERAL'),
('REP-024', 'Amortiguadores Traseros Boxer CT 100', 'Repuesto', 130000.00, 0, 2, 17, 'GENERAL'),
('REP-025', 'Árbol de Levas Pulsar 135', 'Repuesto', 75000.00, 0, 2, 27, 'GENERAL'),
('REP-026', 'Pistón con Anillos AKT 150', 'Repuesto', 40000.00, 9, 3, 19, 'GENERAL'),
('REP-027', 'Empaque Tapa Volante GN 125', 'Repuesto', 8000.00, 27, 6, 37, 'GENERAL'),
('ACC-001', 'Casco Integral GX Motor', 'Accesorio', 160000.00, 0, 2, 20, 'GENERAL'),
('ACC-002', 'Guantes Protectores Fire Parts', 'Accesorio', 70000.00, 0, 3, 21, 'GENERAL'),
('ACC-003', 'Espejos FZ 2.0 / N-Max', 'Accesorio', 30000.00, 9, 2, 19, 'GENERAL'),
('ACC-004', 'Casco Abatible GX Motor', 'Accesorio', 180000.00, 3, 2, 13, 'GENERAL'),
('ACC-005', 'Guantes Protectores Choho Talla M', 'Accesorio', 55000.00, 11, 3, 21, 'GENERAL'),
('ACC-006', 'Espejos CB 125F / CB 190', 'Accesorio', 40000.00, 7, 2, 17, 'GENERAL'),
('ACC-007', 'Candado de Seguridad', 'Accesorio', 20000.00, 7, 4, 26, 'GENERAL'),
('ACC-008', 'Direccionales Pulsar 200 NS', 'Accesorio', 12000.00, 2, 4, 24, 'GENERAL'),
('ACC-009', 'Bombillo LED Dos Contactos', 'Accesorio', 25000.00, 22, 5, 32, 'GENERAL')
ON CONFLICT (sku) DO UPDATE SET
    nombre = EXCLUDED.nombre, categoria = EXCLUDED.categoria, precio_venta = EXCLUDED.precio_venta,
    stock_minimo = EXCLUDED.stock_minimo, stock_maximo = EXCLUDED.stock_maximo, sistema = EXCLUDED.sistema;

-- 6. Pieza - Proveedor (1 = principal, 2 = alternativo)
INSERT INTO pieza_proveedor (pieza_id, proveedor_id, prioridad, costo_pactado)
SELECT p.id, pr.id, rel.prioridad, rel.costo
FROM (VALUES
    ('REP-001', '900123456-1', 1, 7200.00),
    ('REP-001', '800987654-2', 2, 7800.00),
    ('REP-002', '901555666-9', 1, 68200.00),
    ('REP-002', '900123456-1', 2, 73700.00),
    ('REP-003', '900123456-1', 1, 9600.00),
    ('REP-003', '901333444-7', 2, 10400.00),
    ('REP-004', '901333444-7', 1, 26400.00),
    ('REP-004', '901888999-2', 2, 28400.00),
    ('REP-005', '901888999-2', 1, 27200.00),
    ('REP-005', '900777888-4', 2, 29200.00),
    ('REP-006', '900777888-4', 1, 48000.00),
    ('REP-006', '901666777-0', 2, 52000.00),
    ('REP-007', '901666777-0', 1, 17400.00),
    ('REP-007', '800987654-2', 2, 18800.00),
    ('REP-008', '800987654-2', 1, 38400.00),
    ('REP-008', '901444555-8', 2, 41400.00),
    ('REP-009', '901444555-8', 1, 5300.00),
    ('REP-009', '901999000-3', 2, 5700.00),
    ('REP-010', '901999000-3', 1, 27200.00),
    ('REP-010', '901222333-6', 2, 29200.00),
    ('REP-011', '901222333-6', 1, 12000.00),
    ('REP-011', '901777888-1', 2, 13000.00),
    ('REP-012', '901777888-1', 1, 46500.00),
    ('REP-012', '901456789-3', 2, 50300.00),
    ('REP-013', '901456789-3', 1, 12800.00),
    ('REP-013', '901555666-9', 2, 13800.00),
    ('REP-014', '901555666-9', 1, 56100.00),
    ('REP-014', '900123456-1', 2, 60400.00),
    ('REP-015', '900123456-1', 1, 40800.00),
    ('REP-015', '901333444-7', 2, 43800.00),
    ('REP-016', '901333444-7', 1, 42000.00),
    ('REP-016', '901888999-2', 2, 45500.00),
    ('REP-017', '901888999-2', 1, 7400.00),
    ('REP-017', '900777888-4', 2, 8000.00),
    ('REP-018', '900777888-4', 1, 44800.00),
    ('REP-018', '901666777-0', 2, 48300.00),
    ('REP-019', '901666777-0', 1, 13200.00),
    ('REP-019', '800987654-2', 2, 14200.00),
    ('REP-020', '800987654-2', 1, 115600.00),
    ('REP-020', '901444555-8', 2, 124100.00),
    ('REP-021', '901444555-8', 1, 42000.00),
    ('REP-021', '901999000-3', 2, 45500.00),
    ('REP-022', '901999000-3', 1, 43400.00),
    ('REP-022', '901222333-6', 2, 46900.00),
    ('REP-023', '901222333-6', 1, 96000.00),
    ('REP-023', '901777888-1', 2, 103500.00),
    ('REP-024', '901777888-1', 1, 85800.00),
    ('REP-024', '901456789-3', 2, 92300.00),
    ('REP-025', '901456789-3', 1, 51000.00),
    ('REP-025', '901555666-9', 2, 54800.00),
    ('REP-026', '901555666-9', 1, 24000.00),
    ('REP-026', '900123456-1', 2, 26000.00),
    ('REP-027', '900123456-1', 1, 5000.00),
    ('REP-027', '901333444-7', 2, 5400.00),
    ('ACC-001', '901333444-7', 1, 102400.00),
    ('ACC-001', '901888999-2', 2, 110400.00),
    ('ACC-002', '901888999-2', 1, 46200.00),
    ('ACC-002', '900777888-4', 2, 49700.00),
    ('ACC-003', '900777888-4', 1, 20400.00),
    ('ACC-003', '901666777-0', 2, 21900.00),
    ('ACC-004', '901666777-0', 1, 108000.00),
    ('ACC-004', '800987654-2', 2, 117000.00),
    ('ACC-005', '800987654-2', 1, 34100.00),
    ('ACC-005', '901444555-8', 2, 36900.00),
    ('ACC-006', '901444555-8', 1, 25600.00),
    ('ACC-006', '901999000-3', 2, 27600.00),
    ('ACC-007', '901999000-3', 1, 13200.00),
    ('ACC-007', '901222333-6', 2, 14200.00),
    ('ACC-008', '901222333-6', 1, 8200.00),
    ('ACC-008', '901777888-1', 2, 8800.00),
    ('ACC-009', '901777888-1', 1, 15000.00),
    ('ACC-009', '901456789-3', 2, 16300.00)
) AS rel(sku, nit, prioridad, costo)
JOIN pieza p ON p.sku = rel.sku
JOIN proveedor pr ON pr.nit = rel.nit
ON CONFLICT (pieza_id, proveedor_id) DO UPDATE SET prioridad = EXCLUDED.prioridad, costo_pactado = EXCLUDED.costo_pactado;

-- 7. Operación: pedidos, órdenes, garantías, ventas, pagos, caja y tareas
DO $$
DECLARE
    v_admin BIGINT; v_ped BIGINT; v_det BIGINT; v_pago BIGINT;
    v_mec1 BIGINT; v_mec2 BIGINT; v_mec3 BIGINT; v_mec4 BIGINT; v_mec5 BIGINT; v_mec6 BIGINT; v_vend1 BIGINT; v_vend2 BIGINT; v_vend3 BIGINT; v_vend4 BIGINT; v_vend5 BIGINT; v_vend6 BIGINT;
    v_ot1 BIGINT; v_ot2 BIGINT; v_ot3 BIGINT; v_ot4 BIGINT; v_ot5 BIGINT; v_ot6 BIGINT; v_ot7 BIGINT; v_ot8 BIGINT; v_ot9 BIGINT; v_ot10 BIGINT; v_ot11 BIGINT; v_ot12 BIGINT; v_ot13 BIGINT; v_ot14 BIGINT; v_ot15 BIGINT; v_ot16 BIGINT; v_ot17 BIGINT; v_ot18 BIGINT; v_ot19 BIGINT; v_ot20 BIGINT; v_ot21 BIGINT; v_ot22 BIGINT; v_ot23 BIGINT; v_ot24 BIGINT; v_ot25 BIGINT; v_ot26 BIGINT; v_ot27 BIGINT;
    v_venta1 BIGINT; v_venta2 BIGINT; v_venta3 BIGINT; v_venta4 BIGINT; v_venta5 BIGINT; v_venta6 BIGINT; v_venta7 BIGINT; v_venta8 BIGINT; v_venta9 BIGINT; v_venta10 BIGINT; v_venta11 BIGINT; v_venta12 BIGINT; v_venta13 BIGINT; v_venta14 BIGINT; v_venta15 BIGINT;
BEGIN
    -- Guarda de idempotencia: evita duplicar registros operativos en re-ejecuciones
    IF EXISTS (SELECT 1 FROM orden_trabajo LIMIT 1) THEN
        RAISE NOTICE 'Seed operativo ya cargado: se omite inserción duplicada.';
        RETURN;
    END IF;

    v_admin := (SELECT id FROM usuario WHERE username = 'admin');
    v_mec1 := (SELECT id FROM usuario WHERE username = 'empleado1');
    v_mec2 := (SELECT id FROM usuario WHERE username = 'empleado2');
    v_mec3 := (SELECT id FROM usuario WHERE username = 'empleado3');
    v_mec4 := (SELECT id FROM usuario WHERE username = 'empleado4');
    v_mec5 := (SELECT id FROM usuario WHERE username = 'empleado5');
    v_mec6 := (SELECT id FROM usuario WHERE username = 'empleado6');
    v_vend1 := (SELECT id FROM usuario WHERE username = 'vendedor1');
    v_vend2 := (SELECT id FROM usuario WHERE username = 'vendedor2');
    v_vend3 := (SELECT id FROM usuario WHERE username = 'vendedor3');
    v_vend4 := (SELECT id FROM usuario WHERE username = 'vendedor4');
    v_vend5 := (SELECT id FROM usuario WHERE username = 'vendedor5');
    v_vend6 := (SELECT id FROM usuario WHERE username = 'vendedor6');
    PERFORM set_config('app.current_user_id', v_admin::TEXT, TRUE);

    -- A. PEDIDOS A PROVEEDOR
    -- RECIBIDO
    INSERT INTO pedido_proveedor (proveedor_id, usuario_id, fecha_pedido, fecha_entrega_estimada, fecha_entrega_real, estado, total_costo, motivo_incumplimiento, creado_at)
    VALUES ((SELECT id FROM proveedor WHERE nit = '900123456-1'), v_admin, CURRENT_TIMESTAMP - INTERVAL '20 days', CURRENT_DATE - 18, CURRENT_TIMESTAMP - INTERVAL '19 days', 'RECIBIDO', 625600.00, NULL, CURRENT_TIMESTAMP - INTERVAL '20 days')
    RETURNING id INTO v_ped;
    INSERT INTO detalle_pedido_proveedor (pedido_id, pieza_id, cantidad, costo_unitario_pactado, subtotal) VALUES
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-001'), 5, 7200.00, 36000.00),
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-002'), 8, 73700.00, 589600.00);
    UPDATE pieza SET stock_actual = stock_actual + 5 WHERE sku = 'REP-001';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-001'), 'Entrada', 5, CURRENT_TIMESTAMP - INTERVAL '19 days');
    UPDATE pieza SET stock_actual = stock_actual + 8 WHERE sku = 'REP-002';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-002'), 'Entrada', 8, CURRENT_TIMESTAMP - INTERVAL '19 days');

    -- RECIBIDO
    INSERT INTO pedido_proveedor (proveedor_id, usuario_id, fecha_pedido, fecha_entrega_estimada, fecha_entrega_real, estado, total_costo, motivo_incumplimiento, creado_at)
    VALUES ((SELECT id FROM proveedor WHERE nit = '800987654-2'), v_admin, CURRENT_TIMESTAMP - INTERVAL '34 days', CURRENT_DATE - 31, CURRENT_TIMESTAMP - INTERVAL '32 days', 'RECIBIDO', 458400.00, NULL, CURRENT_TIMESTAMP - INTERVAL '34 days')
    RETURNING id INTO v_ped;
    INSERT INTO detalle_pedido_proveedor (pedido_id, pieza_id, cantidad, costo_unitario_pactado, subtotal) VALUES
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-007'), 6, 18800.00, 112800.00),
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-008'), 9, 38400.00, 345600.00);
    UPDATE pieza SET stock_actual = stock_actual + 6 WHERE sku = 'REP-007';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-007'), 'Entrada', 6, CURRENT_TIMESTAMP - INTERVAL '32 days');
    UPDATE pieza SET stock_actual = stock_actual + 9 WHERE sku = 'REP-008';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-008'), 'Entrada', 9, CURRENT_TIMESTAMP - INTERVAL '32 days');

    -- RECIBIDO
    INSERT INTO pedido_proveedor (proveedor_id, usuario_id, fecha_pedido, fecha_entrega_estimada, fecha_entrega_real, estado, total_costo, motivo_incumplimiento, creado_at)
    VALUES ((SELECT id FROM proveedor WHERE nit = '901456789-3'), v_admin, CURRENT_TIMESTAMP - INTERVAL '52 days', CURRENT_DATE - 48, CURRENT_TIMESTAMP - INTERVAL '49 days', 'RECIBIDO', 1156100.00, NULL, CURRENT_TIMESTAMP - INTERVAL '52 days')
    RETURNING id INTO v_ped;
    INSERT INTO detalle_pedido_proveedor (pedido_id, pieza_id, cantidad, costo_unitario_pactado, subtotal) VALUES
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-024'), 7, 92300.00, 646100.00),
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-025'), 10, 51000.00, 510000.00);
    UPDATE pieza SET stock_actual = stock_actual + 7 WHERE sku = 'REP-024';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-024'), 'Entrada', 7, CURRENT_TIMESTAMP - INTERVAL '49 days');
    UPDATE pieza SET stock_actual = stock_actual + 10 WHERE sku = 'REP-025';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-025'), 'Entrada', 10, CURRENT_TIMESTAMP - INTERVAL '49 days');

    -- RECIBIDO
    INSERT INTO pedido_proveedor (proveedor_id, usuario_id, fecha_pedido, fecha_entrega_estimada, fecha_entrega_real, estado, total_costo, motivo_incumplimiento, creado_at)
    VALUES ((SELECT id FROM proveedor WHERE nit = '900777888-4'), v_admin, CURRENT_TIMESTAMP - INTERVAL '70 days', CURRENT_DATE - 67, CURRENT_TIMESTAMP - INTERVAL '68 days', 'RECIBIDO', 905100.00, NULL, CURRENT_TIMESTAMP - INTERVAL '70 days')
    RETURNING id INTO v_ped;
    INSERT INTO detalle_pedido_proveedor (pedido_id, pieza_id, cantidad, costo_unitario_pactado, subtotal) VALUES
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-018'), 8, 44800.00, 358400.00),
    (v_ped, (SELECT id FROM pieza WHERE sku = 'ACC-002'), 11, 49700.00, 546700.00);
    UPDATE pieza SET stock_actual = stock_actual + 8 WHERE sku = 'REP-018';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-018'), 'Entrada', 8, CURRENT_TIMESTAMP - INTERVAL '68 days');
    UPDATE pieza SET stock_actual = stock_actual + 11 WHERE sku = 'ACC-002';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'ACC-002'), 'Entrada', 11, CURRENT_TIMESTAMP - INTERVAL '68 days');

    -- RECIBIDO
    INSERT INTO pedido_proveedor (proveedor_id, usuario_id, fecha_pedido, fecha_entrega_estimada, fecha_entrega_real, estado, total_costo, motivo_incumplimiento, creado_at)
    VALUES ((SELECT id FROM proveedor WHERE nit = '901222333-6'), v_admin, CURRENT_TIMESTAMP - INTERVAL '105 days', CURRENT_DATE - 101, CURRENT_TIMESTAMP - INTERVAL '102 days', 'RECIBIDO', 226200.00, NULL, CURRENT_TIMESTAMP - INTERVAL '105 days')
    RETURNING id INTO v_ped;
    INSERT INTO detalle_pedido_proveedor (pedido_id, pieza_id, cantidad, costo_unitario_pactado, subtotal) VALUES
    (v_ped, (SELECT id FROM pieza WHERE sku = 'ACC-007'), 9, 14200.00, 127800.00),
    (v_ped, (SELECT id FROM pieza WHERE sku = 'ACC-008'), 12, 8200.00, 98400.00);
    UPDATE pieza SET stock_actual = stock_actual + 9 WHERE sku = 'ACC-007';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'ACC-007'), 'Entrada', 9, CURRENT_TIMESTAMP - INTERVAL '102 days');
    UPDATE pieza SET stock_actual = stock_actual + 12 WHERE sku = 'ACC-008';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'ACC-008'), 'Entrada', 12, CURRENT_TIMESTAMP - INTERVAL '102 days');

    -- RECIBIDO
    INSERT INTO pedido_proveedor (proveedor_id, usuario_id, fecha_pedido, fecha_entrega_estimada, fecha_entrega_real, estado, total_costo, motivo_incumplimiento, creado_at)
    VALUES ((SELECT id FROM proveedor WHERE nit = '901333444-7'), v_admin, CURRENT_TIMESTAMP - INTERVAL '200 days', CURRENT_DATE - 196, CURRENT_TIMESTAMP - INTERVAL '197 days', 'RECIBIDO', 1076000.00, NULL, CURRENT_TIMESTAMP - INTERVAL '200 days')
    RETURNING id INTO v_ped;
    INSERT INTO detalle_pedido_proveedor (pedido_id, pieza_id, cantidad, costo_unitario_pactado, subtotal) VALUES
    (v_ped, (SELECT id FROM pieza WHERE sku = 'ACC-001'), 10, 102400.00, 1024000.00),
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-003'), 5, 10400.00, 52000.00);
    UPDATE pieza SET stock_actual = stock_actual + 10 WHERE sku = 'ACC-001';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'ACC-001'), 'Entrada', 10, CURRENT_TIMESTAMP - INTERVAL '197 days');
    UPDATE pieza SET stock_actual = stock_actual + 5 WHERE sku = 'REP-003';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-003'), 'Entrada', 5, CURRENT_TIMESTAMP - INTERVAL '197 days');

    -- RECIBIDO
    INSERT INTO pedido_proveedor (proveedor_id, usuario_id, fecha_pedido, fecha_entrega_estimada, fecha_entrega_real, estado, total_costo, motivo_incumplimiento, creado_at)
    VALUES ((SELECT id FROM proveedor WHERE nit = '901444555-8'), v_admin, CURRENT_TIMESTAMP - INTERVAL '14 days', CURRENT_DATE - 11, CURRENT_TIMESTAMP - INTERVAL '9 days', 'RECIBIDO', 487200.00, NULL, CURRENT_TIMESTAMP - INTERVAL '14 days')
    RETURNING id INTO v_ped;
    INSERT INTO detalle_pedido_proveedor (pedido_id, pieza_id, cantidad, costo_unitario_pactado, subtotal) VALUES
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-008'), 11, 41400.00, 455400.00),
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-009'), 6, 5300.00, 31800.00);
    UPDATE pieza SET stock_actual = stock_actual + 11 WHERE sku = 'REP-008';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-008'), 'Entrada', 11, CURRENT_TIMESTAMP - INTERVAL '9 days');
    UPDATE pieza SET stock_actual = stock_actual + 6 WHERE sku = 'REP-009';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-009'), 'Entrada', 6, CURRENT_TIMESTAMP - INTERVAL '9 days');

    -- RECIBIDO
    INSERT INTO pedido_proveedor (proveedor_id, usuario_id, fecha_pedido, fecha_entrega_estimada, fecha_entrega_real, estado, total_costo, motivo_incumplimiento, creado_at)
    VALUES ((SELECT id FROM proveedor WHERE nit = '901555666-9'), v_admin, CURRENT_TIMESTAMP - INTERVAL '41 days', CURRENT_DATE - 37, CURRENT_TIMESTAMP - INTERVAL '33 days', 'RECIBIDO', 1056800.00, NULL, CURRENT_TIMESTAMP - INTERVAL '41 days')
    RETURNING id INTO v_ped;
    INSERT INTO detalle_pedido_proveedor (pedido_id, pieza_id, cantidad, costo_unitario_pactado, subtotal) VALUES
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-014'), 12, 56100.00, 673200.00),
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-025'), 7, 54800.00, 383600.00);
    UPDATE pieza SET stock_actual = stock_actual + 12 WHERE sku = 'REP-014';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-014'), 'Entrada', 12, CURRENT_TIMESTAMP - INTERVAL '33 days');
    UPDATE pieza SET stock_actual = stock_actual + 7 WHERE sku = 'REP-025';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-025'), 'Entrada', 7, CURRENT_TIMESTAMP - INTERVAL '33 days');

    -- RECIBIDO
    INSERT INTO pedido_proveedor (proveedor_id, usuario_id, fecha_pedido, fecha_entrega_estimada, fecha_entrega_real, estado, total_costo, motivo_incumplimiento, creado_at)
    VALUES ((SELECT id FROM proveedor WHERE nit = '901666777-0'), v_admin, CURRENT_TIMESTAMP - INTERVAL '88 days', CURRENT_DATE - 84, CURRENT_TIMESTAMP - INTERVAL '80 days', 'RECIBIDO', 347100.00, NULL, CURRENT_TIMESTAMP - INTERVAL '88 days')
    RETURNING id INTO v_ped;
    INSERT INTO detalle_pedido_proveedor (pedido_id, pieza_id, cantidad, costo_unitario_pactado, subtotal) VALUES
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-018'), 5, 48300.00, 241500.00),
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-019'), 8, 13200.00, 105600.00);
    UPDATE pieza SET stock_actual = stock_actual + 5 WHERE sku = 'REP-018';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-018'), 'Entrada', 5, CURRENT_TIMESTAMP - INTERVAL '80 days');
    UPDATE pieza SET stock_actual = stock_actual + 8 WHERE sku = 'REP-019';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-019'), 'Entrada', 8, CURRENT_TIMESTAMP - INTERVAL '80 days');

    -- ENVIADO
    INSERT INTO pedido_proveedor (proveedor_id, usuario_id, fecha_pedido, fecha_entrega_estimada, fecha_entrega_real, estado, total_costo, motivo_incumplimiento, creado_at)
    VALUES ((SELECT id FROM proveedor WHERE nit = '901888999-2'), v_admin, CURRENT_TIMESTAMP - INTERVAL '1 days', CURRENT_DATE + 1, NULL, 'ENVIADO', 217600.00, NULL, CURRENT_TIMESTAMP - INTERVAL '1 days')
    RETURNING id INTO v_ped;
    INSERT INTO detalle_pedido_proveedor (pedido_id, pieza_id, cantidad, costo_unitario_pactado, subtotal) VALUES
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-005'), 8, 27200.00, 217600.00);

    -- ENVIADO
    INSERT INTO pedido_proveedor (proveedor_id, usuario_id, fecha_pedido, fecha_entrega_estimada, fecha_entrega_real, estado, total_costo, motivo_incumplimiento, creado_at)
    VALUES ((SELECT id FROM proveedor WHERE nit = '901999000-3'), v_admin, CURRENT_TIMESTAMP - INTERVAL '2 days', CURRENT_DATE + 2, NULL, 'ENVIADO', 347200.00, NULL, CURRENT_TIMESTAMP - INTERVAL '2 days')
    RETURNING id INTO v_ped;
    INSERT INTO detalle_pedido_proveedor (pedido_id, pieza_id, cantidad, costo_unitario_pactado, subtotal) VALUES
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-022'), 8, 43400.00, 347200.00);

    -- ENVIADO
    INSERT INTO pedido_proveedor (proveedor_id, usuario_id, fecha_pedido, fecha_entrega_estimada, fecha_entrega_real, estado, total_costo, motivo_incumplimiento, creado_at)
    VALUES ((SELECT id FROM proveedor WHERE nit = '900777888-4'), v_admin, CURRENT_TIMESTAMP - INTERVAL '3 days', CURRENT_DATE + 3, NULL, 'ENVIADO', 384000.00, NULL, CURRENT_TIMESTAMP - INTERVAL '3 days')
    RETURNING id INTO v_ped;
    INSERT INTO detalle_pedido_proveedor (pedido_id, pieza_id, cantidad, costo_unitario_pactado, subtotal) VALUES
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-006'), 8, 48000.00, 384000.00);

    -- REASIGNAR 1 (Proveedor alternativo real de REP-025: 901555666-9, recalcula $51.000 -> $54.800)
    INSERT INTO pedido_proveedor (proveedor_id, usuario_id, fecha_pedido, fecha_entrega_estimada, fecha_entrega_real, estado, total_costo, motivo_incumplimiento, creado_at)
    VALUES ((SELECT id FROM proveedor WHERE nit = '901456789-3'), v_admin, CURRENT_TIMESTAMP - INTERVAL '5 days', CURRENT_DATE - 2, NULL, 'ENVIADO', 587300.00, NULL, CURRENT_TIMESTAMP - INTERVAL '5 days')
    RETURNING id INTO v_ped;
    INSERT INTO detalle_pedido_proveedor (pedido_id, pieza_id, cantidad, costo_unitario_pactado, subtotal) VALUES
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-025'), 8, 51000.00, 408000.00),
    (v_ped, (SELECT id FROM pieza WHERE sku = 'ACC-009'), 11, 16300.00, 179300.00);
    PERFORM fn_reasignar_pedido_proveedor(v_ped, (SELECT id FROM proveedor WHERE nit = '901555666-9'), v_admin, 'Incumplimiento de despacho por quiebre de inventario en bodega del proveedor.');

    -- REASIGNAR 2 (Proveedor alternativo real de ACC-001: 901888999-2, recalcula $102.400 -> $110.400)
    INSERT INTO pedido_proveedor (proveedor_id, usuario_id, fecha_pedido, fecha_entrega_estimada, fecha_entrega_real, estado, total_costo, motivo_incumplimiento, creado_at)
    VALUES ((SELECT id FROM proveedor WHERE nit = '901333444-7'), v_admin, CURRENT_TIMESTAMP - INTERVAL '11 days', CURRENT_DATE - 8, NULL, 'ENVIADO', 1277400.00, NULL, CURRENT_TIMESTAMP - INTERVAL '11 days')
    RETURNING id INTO v_ped;
    INSERT INTO detalle_pedido_proveedor (pedido_id, pieza_id, cantidad, costo_unitario_pactado, subtotal) VALUES
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-027'), 9, 5400.00, 48600.00),
    (v_ped, (SELECT id FROM pieza WHERE sku = 'ACC-001'), 12, 102400.00, 1228800.00);
    PERFORM fn_reasignar_pedido_proveedor(v_ped, (SELECT id FROM proveedor WHERE nit = '901888999-2'), v_admin, 'Incumplimiento de despacho por quiebre de inventario en bodega del proveedor.');

    -- INCUMPLIDO
    INSERT INTO pedido_proveedor (proveedor_id, usuario_id, fecha_pedido, fecha_entrega_estimada, fecha_entrega_real, estado, total_costo, motivo_incumplimiento, creado_at)
    VALUES ((SELECT id FROM proveedor WHERE nit = '800987654-2'), v_admin, CURRENT_TIMESTAMP - INTERVAL '8 days', CURRENT_DATE - 6, NULL, 'INCUMPLIDO', 421900.00, 'Retraso logístico en transporte intermunicipal sin confirmación de fecha de entrega.', CURRENT_TIMESTAMP - INTERVAL '8 days')
    RETURNING id INTO v_ped;
    INSERT INTO detalle_pedido_proveedor (pedido_id, pieza_id, cantidad, costo_unitario_pactado, subtotal) VALUES
    (v_ped, (SELECT id FROM pieza WHERE sku = 'ACC-005'), 11, 34100.00, 375100.00),
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-001'), 6, 7800.00, 46800.00);

    -- INCUMPLIDO
    INSERT INTO pedido_proveedor (proveedor_id, usuario_id, fecha_pedido, fecha_entrega_estimada, fecha_entrega_real, estado, total_costo, motivo_incumplimiento, creado_at)
    VALUES ((SELECT id FROM proveedor WHERE nit = '901333444-7'), v_admin, CURRENT_TIMESTAMP - INTERVAL '60 days', CURRENT_DATE - 55, NULL, 'INCUMPLIDO', 623400.00, 'El proveedor reportó referencia descontinuada después de confirmar el pedido.', CURRENT_TIMESTAMP - INTERVAL '60 days')
    RETURNING id INTO v_ped;
    INSERT INTO detalle_pedido_proveedor (pedido_id, pieza_id, cantidad, costo_unitario_pactado, subtotal) VALUES
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-004'), 12, 26400.00, 316800.00),
    (v_ped, (SELECT id FROM pieza WHERE sku = 'REP-015'), 7, 43800.00, 306600.00);

    -- B. ÓRDENES DE TRABAJO Y GARANTÍAS
    -- OT 1: ENTREGADA / garantía VIGENTE
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'AAA123'), v_mec1, v_vend2, NULL, 'EN_PROCESO', 'Mantenimiento preventivo de frenos y cambio de kit de arrastre.', TRUE, 60000.00, 194000.00, 'ALTA', 8137, 45, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '5 days')
    RETURNING id INTO v_ot1;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot1, (SELECT id FROM pieza WHERE sku = 'REP-001'), 2, FALSE, 'ALTA', CURRENT_TIMESTAMP - INTERVAL '5 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot1, (SELECT id FROM pieza WHERE sku = 'REP-002'), 1, FALSE, 'ALTA', CURRENT_TIMESTAMP - INTERVAL '5 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'ENTREGADA' WHERE id = v_ot1;
    INSERT INTO garantia_orden (orden_id, km_entrega, dias_cobertura, km_limite_cobertura, fecha_vencimiento, chk_torque_seguridad, chk_frenos_transmision, chk_sistema_electrico, chk_estanqueidad_empaques, chk_prueba_ruta_aprobada, series_lotes_piezas, observaciones_tecnicas, estado_garantia, creado_at)
    VALUES (v_ot1, 8137, 30, 10137, CURRENT_DATE + 25, TRUE, TRUE, TRUE, TRUE, TRUE, 'LOTE-2026-001', 'Torque verificado y prueba de ruta aprobada sin novedades.', 'VIGENTE', CURRENT_TIMESTAMP - INTERVAL '5 days');

    -- OT 2: ENTREGADA / garantía VENCIDA
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'BBB456'), v_mec2, v_vend3, NULL, 'EN_PROCESO', 'Cambio de aceite, filtro y revisión de pastillas.', TRUE, 25000.00, 80000.00, 'MEDIA', 9274, 62, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '45 days')
    RETURNING id INTO v_ot2;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot2, (SELECT id FROM pieza WHERE sku = 'REP-004'), 1, FALSE, 'MEDIA', CURRENT_TIMESTAMP - INTERVAL '45 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot2, (SELECT id FROM pieza WHERE sku = 'REP-003'), 1, FALSE, 'MEDIA', CURRENT_TIMESTAMP - INTERVAL '45 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'ENTREGADA' WHERE id = v_ot2;
    INSERT INTO garantia_orden (orden_id, km_entrega, dias_cobertura, km_limite_cobertura, fecha_vencimiento, chk_torque_seguridad, chk_frenos_transmision, chk_sistema_electrico, chk_estanqueidad_empaques, chk_prueba_ruta_aprobada, series_lotes_piezas, observaciones_tecnicas, estado_garantia, creado_at)
    VALUES (v_ot2, 9274, 30, 11274, CURRENT_DATE - 15, TRUE, TRUE, TRUE, TRUE, TRUE, 'LOTE-2026-002', 'Entrega conforme, sin fugas ni ruidos.', 'VENCIDA', CURRENT_TIMESTAMP - INTERVAL '45 days');

    -- OT 3: ENTREGADA / garantía RECLAMADA
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'CCC789'), v_mec3, v_vend4, NULL, 'EN_PROCESO', 'Falla de encendido: revisión de bobina y bujía.', TRUE, 40000.00, 112000.00, 'BAJA', 10411, 79, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '12 days')
    RETURNING id INTO v_ot3;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot3, (SELECT id FROM pieza WHERE sku = 'REP-008'), 1, FALSE, 'BAJA', CURRENT_TIMESTAMP - INTERVAL '12 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot3, (SELECT id FROM pieza WHERE sku = 'REP-017'), 1, FALSE, 'BAJA', CURRENT_TIMESTAMP - INTERVAL '12 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'ENTREGADA' WHERE id = v_ot3;
    INSERT INTO garantia_orden (orden_id, km_entrega, dias_cobertura, km_limite_cobertura, fecha_vencimiento, chk_torque_seguridad, chk_frenos_transmision, chk_sistema_electrico, chk_estanqueidad_empaques, chk_prueba_ruta_aprobada, series_lotes_piezas, observaciones_tecnicas, estado_garantia, creado_at)
    VALUES (v_ot3, 10411, 30, 12411, CURRENT_DATE + 18, TRUE, TRUE, TRUE, TRUE, TRUE, 'LOTE-2026-003', 'Reclamo aprobado por defecto de fábrica dentro de cobertura.', 'RECLAMADA', CURRENT_TIMESTAMP - INTERVAL '12 days');

    -- OT 4: ENTREGADA / garantía ANULADA_POR_MANIPULACION
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'DDD321'), v_mec4, v_vend5, NULL, 'EN_PROCESO', 'Frenado deficiente: cambio de disco delantero y líquido.', TRUE, 45000.00, 133000.00, 'ALTA', 11548, 96, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '18 days')
    RETURNING id INTO v_ot4;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot4, (SELECT id FROM pieza WHERE sku = 'REP-006'), 1, FALSE, 'ALTA', CURRENT_TIMESTAMP - INTERVAL '18 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot4, (SELECT id FROM pieza WHERE sku = 'REP-009'), 1, FALSE, 'ALTA', CURRENT_TIMESTAMP - INTERVAL '18 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'ENTREGADA' WHERE id = v_ot4;
    INSERT INTO garantia_orden (orden_id, km_entrega, dias_cobertura, km_limite_cobertura, fecha_vencimiento, chk_torque_seguridad, chk_frenos_transmision, chk_sistema_electrico, chk_estanqueidad_empaques, chk_prueba_ruta_aprobada, series_lotes_piezas, observaciones_tecnicas, estado_garantia, creado_at)
    VALUES (v_ot4, 11548, 30, 13548, CURRENT_DATE + 12, TRUE, TRUE, TRUE, TRUE, TRUE, 'LOTE-2026-004', 'Garantía anulada: intervención en taller externo no autorizado.', 'ANULADA_POR_MANIPULACION', CURRENT_TIMESTAMP - INTERVAL '18 days');

    -- OT 5: ENTREGADA / garantía VIGENTE
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'EEE654'), v_mec5, v_vend6, NULL, 'EN_PROCESO', 'Cambio de pastillas traseras y lubricación de cadena.', TRUE, 30000.00, 90000.00, 'MEDIA', 12685, 113, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '9 days')
    RETURNING id INTO v_ot5;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot5, (SELECT id FROM pieza WHERE sku = 'REP-010'), 1, FALSE, 'MEDIA', CURRENT_TIMESTAMP - INTERVAL '9 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot5, (SELECT id FROM pieza WHERE sku = 'REP-019'), 1, FALSE, 'MEDIA', CURRENT_TIMESTAMP - INTERVAL '9 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'ENTREGADA' WHERE id = v_ot5;
    INSERT INTO garantia_orden (orden_id, km_entrega, dias_cobertura, km_limite_cobertura, fecha_vencimiento, chk_torque_seguridad, chk_frenos_transmision, chk_sistema_electrico, chk_estanqueidad_empaques, chk_prueba_ruta_aprobada, series_lotes_piezas, observaciones_tecnicas, estado_garantia, creado_at)
    VALUES (v_ot5, 12685, 30, 14685, CURRENT_DATE + 21, TRUE, TRUE, TRUE, TRUE, TRUE, 'LOTE-2026-005', 'Torque verificado y prueba de ruta aprobada sin novedades.', 'VIGENTE', CURRENT_TIMESTAMP - INTERVAL '9 days');

    -- OT 6: ENTREGADA / garantía VENCIDA
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'FFF987'), v_mec6, v_vend1, NULL, 'EN_PROCESO', 'Cambio de bandas traseras y guaya de freno.', TRUE, 35000.00, 75000.00, 'BAJA', 13822, 130, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '98 days')
    RETURNING id INTO v_ot6;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot6, (SELECT id FROM pieza WHERE sku = 'REP-011'), 1, FALSE, 'BAJA', CURRENT_TIMESTAMP - INTERVAL '98 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot6, (SELECT id FROM pieza WHERE sku = 'REP-013'), 1, FALSE, 'BAJA', CURRENT_TIMESTAMP - INTERVAL '98 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'ENTREGADA' WHERE id = v_ot6;
    INSERT INTO garantia_orden (orden_id, km_entrega, dias_cobertura, km_limite_cobertura, fecha_vencimiento, chk_torque_seguridad, chk_frenos_transmision, chk_sistema_electrico, chk_estanqueidad_empaques, chk_prueba_ruta_aprobada, series_lotes_piezas, observaciones_tecnicas, estado_garantia, creado_at)
    VALUES (v_ot6, 13822, 30, 15822, CURRENT_DATE - 68, TRUE, TRUE, TRUE, TRUE, TRUE, 'LOTE-2026-006', 'Entrega conforme, sin fugas ni ruidos.', 'VENCIDA', CURRENT_TIMESTAMP - INTERVAL '98 days');

    -- OT 7: ENTREGADA / garantía RECLAMADA
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'GGG147'), v_mec1, v_vend2, NULL, 'EN_PROCESO', 'Clutch patinando: cambio de discos y aceite sintético.', TRUE, 70000.00, 210000.00, 'ALTA', 14959, 47, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '16 days')
    RETURNING id INTO v_ot7;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot7, (SELECT id FROM pieza WHERE sku = 'REP-016'), 1, FALSE, 'ALTA', CURRENT_TIMESTAMP - INTERVAL '16 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot7, (SELECT id FROM pieza WHERE sku = 'REP-018'), 1, FALSE, 'ALTA', CURRENT_TIMESTAMP - INTERVAL '16 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'ENTREGADA' WHERE id = v_ot7;
    INSERT INTO garantia_orden (orden_id, km_entrega, dias_cobertura, km_limite_cobertura, fecha_vencimiento, chk_torque_seguridad, chk_frenos_transmision, chk_sistema_electrico, chk_estanqueidad_empaques, chk_prueba_ruta_aprobada, series_lotes_piezas, observaciones_tecnicas, estado_garantia, creado_at)
    VALUES (v_ot7, 14959, 30, 16959, CURRENT_DATE + 14, TRUE, TRUE, TRUE, TRUE, TRUE, 'LOTE-2026-007', 'Reclamo aprobado por defecto de fábrica dentro de cobertura.', 'RECLAMADA', CURRENT_TIMESTAMP - INTERVAL '16 days');

    -- OT 8: ENTREGADA / garantía ANULADA_POR_MANIPULACION
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'HJK12D'), v_mec2, v_vend3, NULL, 'EN_PROCESO', 'Cadena estirada: cambio de kit de arrastre.', TRUE, 40000.00, 145000.00, 'MEDIA', 16096, 64, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '22 days')
    RETURNING id INTO v_ot8;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot8, (SELECT id FROM pieza WHERE sku = 'REP-014'), 1, FALSE, 'MEDIA', CURRENT_TIMESTAMP - INTERVAL '22 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot8, (SELECT id FROM pieza WHERE sku = 'REP-019'), 1, FALSE, 'MEDIA', CURRENT_TIMESTAMP - INTERVAL '22 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'ENTREGADA' WHERE id = v_ot8;
    INSERT INTO garantia_orden (orden_id, km_entrega, dias_cobertura, km_limite_cobertura, fecha_vencimiento, chk_torque_seguridad, chk_frenos_transmision, chk_sistema_electrico, chk_estanqueidad_empaques, chk_prueba_ruta_aprobada, series_lotes_piezas, observaciones_tecnicas, estado_garantia, creado_at)
    VALUES (v_ot8, 16096, 30, 18096, CURRENT_DATE + 8, TRUE, TRUE, TRUE, TRUE, TRUE, 'LOTE-2026-008', 'Garantía anulada: intervención en taller externo no autorizado.', 'ANULADA_POR_MANIPULACION', CURRENT_TIMESTAMP - INTERVAL '22 days');

    -- OT 9: ENTREGADA / garantía VIGENTE
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'KLM34E'), v_mec3, v_vend4, NULL, 'EN_PROCESO', 'Moto no carga batería: cambio de regulador.', TRUE, 35000.00, 117000.00, 'BAJA', 17233, 81, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '13 days')
    RETURNING id INTO v_ot9;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot9, (SELECT id FROM pieza WHERE sku = 'REP-021'), 1, FALSE, 'BAJA', CURRENT_TIMESTAMP - INTERVAL '13 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot9, (SELECT id FROM pieza WHERE sku = 'REP-017'), 1, FALSE, 'BAJA', CURRENT_TIMESTAMP - INTERVAL '13 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'ENTREGADA' WHERE id = v_ot9;
    INSERT INTO garantia_orden (orden_id, km_entrega, dias_cobertura, km_limite_cobertura, fecha_vencimiento, chk_torque_seguridad, chk_frenos_transmision, chk_sistema_electrico, chk_estanqueidad_empaques, chk_prueba_ruta_aprobada, series_lotes_piezas, observaciones_tecnicas, estado_garantia, creado_at)
    VALUES (v_ot9, 17233, 30, 19233, CURRENT_DATE + 17, TRUE, TRUE, TRUE, TRUE, TRUE, 'LOTE-2026-009', 'Torque verificado y prueba de ruta aprobada sin novedades.', 'VIGENTE', CURRENT_TIMESTAMP - INTERVAL '13 days');

    -- OT 10: ENTREGADA / garantía VENCIDA
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'MNP56F'), v_mec4, v_vend5, NULL, 'EN_PROCESO', 'Cambio de llanta trasera y revisión de frenos.', TRUE, 25000.00, 195000.00, 'ALTA', 18370, 98, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '190 days')
    RETURNING id INTO v_ot10;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot10, (SELECT id FROM pieza WHERE sku = 'REP-023'), 1, FALSE, 'ALTA', CURRENT_TIMESTAMP - INTERVAL '190 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot10, (SELECT id FROM pieza WHERE sku = 'REP-011'), 1, FALSE, 'ALTA', CURRENT_TIMESTAMP - INTERVAL '190 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'ENTREGADA' WHERE id = v_ot10;
    INSERT INTO garantia_orden (orden_id, km_entrega, dias_cobertura, km_limite_cobertura, fecha_vencimiento, chk_torque_seguridad, chk_frenos_transmision, chk_sistema_electrico, chk_estanqueidad_empaques, chk_prueba_ruta_aprobada, series_lotes_piezas, observaciones_tecnicas, estado_garantia, creado_at)
    VALUES (v_ot10, 18370, 30, 20370, CURRENT_DATE - 160, TRUE, TRUE, TRUE, TRUE, TRUE, 'LOTE-2026-010', 'Entrega conforme, sin fugas ni ruidos.', 'VENCIDA', CURRENT_TIMESTAMP - INTERVAL '190 days');

    -- OT 11: ENTREGADA / garantía RECLAMADA
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'PQR78C'), v_mec5, v_vend6, NULL, 'EN_PROCESO', 'Suspensión trasera vencida: cambio de amortiguadores.', TRUE, 45000.00, 215000.00, 'MEDIA', 19507, 115, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '20 days')
    RETURNING id INTO v_ot11;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot11, (SELECT id FROM pieza WHERE sku = 'REP-024'), 1, FALSE, 'MEDIA', CURRENT_TIMESTAMP - INTERVAL '20 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot11, (SELECT id FROM pieza WHERE sku = 'REP-004'), 1, FALSE, 'MEDIA', CURRENT_TIMESTAMP - INTERVAL '20 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'ENTREGADA' WHERE id = v_ot11;
    INSERT INTO garantia_orden (orden_id, km_entrega, dias_cobertura, km_limite_cobertura, fecha_vencimiento, chk_torque_seguridad, chk_frenos_transmision, chk_sistema_electrico, chk_estanqueidad_empaques, chk_prueba_ruta_aprobada, series_lotes_piezas, observaciones_tecnicas, estado_garantia, creado_at)
    VALUES (v_ot11, 19507, 30, 21507, CURRENT_DATE + 10, TRUE, TRUE, TRUE, TRUE, TRUE, 'LOTE-2026-011', 'Reclamo aprobado por defecto de fábrica dentro de cobertura.', 'RECLAMADA', CURRENT_TIMESTAMP - INTERVAL '20 days');

    -- OT 12: ENTREGADA / garantía ANULADA_POR_MANIPULACION
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'RST90D'), v_mec6, v_vend1, NULL, 'EN_PROCESO', 'Ruido en culata: cambio de árbol de levas y empaque.', TRUE, 90000.00, 181000.00, 'BAJA', 20644, 132, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '26 days')
    RETURNING id INTO v_ot12;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot12, (SELECT id FROM pieza WHERE sku = 'REP-025'), 1, FALSE, 'BAJA', CURRENT_TIMESTAMP - INTERVAL '26 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot12, (SELECT id FROM pieza WHERE sku = 'REP-027'), 2, FALSE, 'BAJA', CURRENT_TIMESTAMP - INTERVAL '26 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'ENTREGADA' WHERE id = v_ot12;
    INSERT INTO garantia_orden (orden_id, km_entrega, dias_cobertura, km_limite_cobertura, fecha_vencimiento, chk_torque_seguridad, chk_frenos_transmision, chk_sistema_electrico, chk_estanqueidad_empaques, chk_prueba_ruta_aprobada, series_lotes_piezas, observaciones_tecnicas, estado_garantia, creado_at)
    VALUES (v_ot12, 20644, 30, 22644, CURRENT_DATE + 4, TRUE, TRUE, TRUE, TRUE, TRUE, 'LOTE-2026-012', 'Garantía anulada: intervención en taller externo no autorizado.', 'ANULADA_POR_MANIPULACION', CURRENT_TIMESTAMP - INTERVAL '26 days');

    -- OT 13: EN_PROCESO (hija garantía OT 3)
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'CCC789'), v_mec1, v_vend2, v_ot3, 'EN_PROCESO', 'Reemplazo sin costo por reclamo válido de garantía sobre la orden anterior.', TRUE, 0.00, 0.00, 'ALTA', 10811, 49, TRUE, CURRENT_TIMESTAMP - INTERVAL '25 minutes', CURRENT_TIMESTAMP - INTERVAL '2 hours')
    RETURNING id INTO v_ot13;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot13, (SELECT id FROM pieza WHERE sku = 'REP-008'), 1, TRUE, 'ALTA', CURRENT_TIMESTAMP - INTERVAL '2 hours') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);

    -- OT 14: EN_PROCESO (hija garantía OT 7)
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'GGG147'), v_mec2, v_vend3, v_ot7, 'EN_PROCESO', 'Reemplazo sin costo por reclamo válido de garantía sobre la orden anterior.', TRUE, 0.00, 0.00, 'MEDIA', 15359, 66, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '1 days')
    RETURNING id INTO v_ot14;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot14, (SELECT id FROM pieza WHERE sku = 'REP-016'), 1, TRUE, 'MEDIA', CURRENT_TIMESTAMP - INTERVAL '1 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);

    -- OT 15: EN_PROCESO (hija garantía OT 11)
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'PQR78C'), v_mec3, v_vend4, v_ot11, 'EN_PROCESO', 'Reemplazo sin costo por reclamo válido de garantía sobre la orden anterior.', TRUE, 0.00, 0.00, 'BAJA', 19907, 83, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '2 days')
    RETURNING id INTO v_ot15;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot15, (SELECT id FROM pieza WHERE sku = 'REP-024'), 1, TRUE, 'BAJA', CURRENT_TIMESTAMP - INTERVAL '2 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);

    -- OT 16: FINALIZADA
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'BCD87C'), v_mec4, v_vend5, NULL, 'EN_PROCESO', 'Mantenimiento preventivo de frenos y cambio de kit de arrastre.', TRUE, 60000.00, 194000.00, 'ALTA', 25192, 100, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '1 days')
    RETURNING id INTO v_ot16;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot16, (SELECT id FROM pieza WHERE sku = 'REP-001'), 2, FALSE, 'ALTA', CURRENT_TIMESTAMP - INTERVAL '1 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot16, (SELECT id FROM pieza WHERE sku = 'REP-002'), 1, FALSE, 'ALTA', CURRENT_TIMESTAMP - INTERVAL '1 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'FINALIZADA' WHERE id = v_ot16;

    -- OT 17: FINALIZADA
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'DFG09D'), v_mec5, v_vend6, NULL, 'EN_PROCESO', 'Cambio de aceite, filtro y revisión de pastillas.', TRUE, 25000.00, 80000.00, 'MEDIA', 26329, 117, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '2 days')
    RETURNING id INTO v_ot17;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot17, (SELECT id FROM pieza WHERE sku = 'REP-004'), 1, FALSE, 'MEDIA', CURRENT_TIMESTAMP - INTERVAL '2 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot17, (SELECT id FROM pieza WHERE sku = 'REP-003'), 1, FALSE, 'MEDIA', CURRENT_TIMESTAMP - INTERVAL '2 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'FINALIZADA' WHERE id = v_ot17;

    -- OT 18: FINALIZADA
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'FGH32E'), v_mec6, v_vend1, NULL, 'EN_PROCESO', 'Cambio de pastillas traseras y lubricación de cadena.', TRUE, 30000.00, 90000.00, 'BAJA', 27466, 134, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '3 days')
    RETURNING id INTO v_ot18;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot18, (SELECT id FROM pieza WHERE sku = 'REP-010'), 1, FALSE, 'BAJA', CURRENT_TIMESTAMP - INTERVAL '3 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot18, (SELECT id FROM pieza WHERE sku = 'REP-019'), 1, FALSE, 'BAJA', CURRENT_TIMESTAMP - INTERVAL '3 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'FINALIZADA' WHERE id = v_ot18;

    -- OT 19: EN_PROCESO
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'JKL54F'), v_mec1, v_vend2, NULL, 'EN_PROCESO', 'Falla de encendido: revisión de bobina y bujía.', TRUE, 40000.00, 100000.00, 'ALTA', 28603, 51, TRUE, CURRENT_TIMESTAMP - INTERVAL '15 minutes', CURRENT_TIMESTAMP - INTERVAL '2 hours')
    RETURNING id INTO v_ot19;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot19, (SELECT id FROM pieza WHERE sku = 'REP-008'), 1, FALSE, 'ALTA', CURRENT_TIMESTAMP - INTERVAL '2 hours') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, estado_solicitud, urgencia) VALUES (v_ot19, (SELECT id FROM pieza WHERE sku = 'REP-017'), 1, 'SOLICITADA', 'ALTA');

    -- OT 20: EN_PROCESO
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'LMN76G'), v_mec2, v_vend3, NULL, 'EN_PROCESO', 'Clutch patinando: cambio de discos y aceite sintético.', TRUE, 70000.00, 140000.00, 'MEDIA', 29740, 68, TRUE, CURRENT_TIMESTAMP - INTERVAL '25 minutes', CURRENT_TIMESTAMP - INTERVAL '2 hours')
    RETURNING id INTO v_ot20;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot20, (SELECT id FROM pieza WHERE sku = 'REP-016'), 1, FALSE, 'MEDIA', CURRENT_TIMESTAMP - INTERVAL '2 hours') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, estado_solicitud, urgencia) VALUES (v_ot20, (SELECT id FROM pieza WHERE sku = 'REP-018'), 1, 'SOLICITADA', 'ALTA');

    -- OT 21: EN_PROCESO
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'NPQ98C'), v_mec3, v_vend4, NULL, 'EN_PROCESO', 'Moto no carga batería: cambio de regulador.', TRUE, 35000.00, 105000.00, 'BAJA', 30877, 85, TRUE, CURRENT_TIMESTAMP - INTERVAL '35 minutes', CURRENT_TIMESTAMP - INTERVAL '2 hours')
    RETURNING id INTO v_ot21;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot21, (SELECT id FROM pieza WHERE sku = 'REP-021'), 1, FALSE, 'BAJA', CURRENT_TIMESTAMP - INTERVAL '2 hours') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, estado_solicitud, urgencia) VALUES (v_ot21, (SELECT id FROM pieza WHERE sku = 'REP-017'), 1, 'SOLICITADA', 'ALTA');

    -- OT 22: DIAGNOSTICO
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'AAA123'), v_mec4, v_vend5, NULL, 'DIAGNOSTICO', 'Ruido metálico en rueda delantera y revisión pre-viaje.', TRUE, 0.00, 0.00, 'ALTA', 32014, 0, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '2 hours')
    RETURNING id INTO v_ot22;

    -- OT 23: DIAGNOSTICO
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'BBB456'), v_mec5, v_vend6, NULL, 'DIAGNOSTICO', 'Pérdida de potencia en subida; pendiente diagnóstico.', TRUE, 0.00, 0.00, 'MEDIA', 33151, 0, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '2 hours')
    RETURNING id INTO v_ot23;

    -- OT 24: PENDIENTE
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'CCC789'), v_mec6, v_vend1, NULL, 'PENDIENTE', 'Cambio de batería a la espera de repuesto (agotado).', TRUE, 20000.00, 20000.00, 'BAJA', 34288, 0, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '1 days')
    RETURNING id INTO v_ot24;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, estado_solicitud, urgencia) VALUES (v_ot24, (SELECT id FROM pieza WHERE sku = 'REP-022'), 1, 'SOLICITADA', 'ALTA');

    -- OT 25: CANCELADA
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'DDD321'), v_mec1, v_vend2, NULL, 'EN_PROCESO', 'Cambio de aceite, filtro y revisión de pastillas.', TRUE, 25000.00, 80000.00, 'ALTA', 35425, 53, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '3 days')
    RETURNING id INTO v_ot25;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot25, (SELECT id FROM pieza WHERE sku = 'REP-004'), 1, FALSE, 'ALTA', CURRENT_TIMESTAMP - INTERVAL '3 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot25, (SELECT id FROM pieza WHERE sku = 'REP-003'), 1, FALSE, 'ALTA', CURRENT_TIMESTAMP - INTERVAL '3 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'CANCELADA', motivo_cancelacion = 'Cliente desistió de la reparación por presupuesto y retiró el vehículo.' WHERE id = v_ot25;

    -- OT 26: CANCELADA
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'EEE654'), v_mec2, v_vend3, NULL, 'EN_PROCESO', 'Cambio de bandas traseras y guaya de freno.', TRUE, 35000.00, 75000.00, 'MEDIA', 36562, 70, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '12 days')
    RETURNING id INTO v_ot26;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot26, (SELECT id FROM pieza WHERE sku = 'REP-011'), 1, FALSE, 'MEDIA', CURRENT_TIMESTAMP - INTERVAL '12 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot26, (SELECT id FROM pieza WHERE sku = 'REP-013'), 1, FALSE, 'MEDIA', CURRENT_TIMESTAMP - INTERVAL '12 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'CANCELADA', motivo_cancelacion = 'Cliente no autorizó el cambio de piezas y solicitó entrega inmediata.' WHERE id = v_ot26;

    -- OT 27: CANCELADA
    INSERT INTO orden_trabajo (vehiculo_id, mecanico_asignado_id, vendedor_id, orden_padre_garantia_id, estado, descripcion_ingreso, viabilidad_tecnica, costo_mano_obra, total_orden, prioridad, kilometraje_ingreso, tiempo_trabajado_min, cronometro_activo, cronometro_inicio_at, creado_at)
    VALUES ((SELECT id FROM vehiculo WHERE placa = 'FFF987'), v_mec3, v_vend4, NULL, 'EN_PROCESO', 'Cambio de llanta trasera y revisión de frenos.', TRUE, 25000.00, 195000.00, 'BAJA', 37699, 87, FALSE, NULL, CURRENT_TIMESTAMP - INTERVAL '21 days')
    RETURNING id INTO v_ot27;
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot27, (SELECT id FROM pieza WHERE sku = 'REP-023'), 1, FALSE, 'BAJA', CURRENT_TIMESTAMP - INTERVAL '21 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    INSERT INTO detalle_orden (orden_id, pieza_id, cantidad, cubierto_por_garantia, urgencia, creado_at) VALUES (v_ot27, (SELECT id FROM pieza WHERE sku = 'REP-011'), 1, FALSE, 'BAJA', CURRENT_TIMESTAMP - INTERVAL '21 days') RETURNING id INTO v_det;
    PERFORM fn_aprobar_pieza_orden(v_det, v_admin);
    UPDATE orden_trabajo SET estado = 'CANCELADA', motivo_cancelacion = 'Se canceló por viaje del cliente; reprogramará el servicio.' WHERE id = v_ot27;

    -- C. VENTAS DE MOSTRADOR
    PERFORM set_config('app.current_user_id', v_vend1::TEXT, TRUE);
    INSERT INTO venta_mostrador (cliente_id, vendedor_id, fecha_venta, total, estado, observaciones, creado_at)
    VALUES ((SELECT id FROM cliente WHERE documento = '10101010'), v_vend1, CURRENT_TIMESTAMP - INTERVAL '2 hours', 230000.00, 'COMPLETADA', 'Venta de mostrador', CURRENT_TIMESTAMP - INTERVAL '2 hours')
    RETURNING id INTO v_venta1;
    INSERT INTO detalle_venta (venta_id, pieza_id, cantidad, precio_unitario_historico, subtotal) VALUES
    (v_venta1, (SELECT id FROM pieza WHERE sku = 'ACC-001'), 1, 160000.00, 160000.00),
    (v_venta1, (SELECT id FROM pieza WHERE sku = 'ACC-002'), 1, 70000.00, 70000.00);
    UPDATE pieza SET stock_actual = stock_actual - 1 WHERE sku = 'ACC-001';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'ACC-001'), 'Salida', 1, CURRENT_TIMESTAMP - INTERVAL '2 hours');
    UPDATE pieza SET stock_actual = stock_actual - 1 WHERE sku = 'ACC-002';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'ACC-002'), 'Salida', 1, CURRENT_TIMESTAMP - INTERVAL '2 hours');

    PERFORM set_config('app.current_user_id', v_vend2::TEXT, TRUE);
    INSERT INTO venta_mostrador (cliente_id, vendedor_id, fecha_venta, total, estado, observaciones, creado_at)
    VALUES (NULL, v_vend2, CURRENT_TIMESTAMP - INTERVAL '3 hours', 80000.00, 'COMPLETADA', 'Venta de mostrador - Consumidor Final', CURRENT_TIMESTAMP - INTERVAL '3 hours')
    RETURNING id INTO v_venta2;
    INSERT INTO detalle_venta (venta_id, pieza_id, cantidad, precio_unitario_historico, subtotal) VALUES
    (v_venta2, (SELECT id FROM pieza WHERE sku = 'REP-004'), 2, 40000.00, 80000.00);
    UPDATE pieza SET stock_actual = stock_actual - 2 WHERE sku = 'REP-004';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-004'), 'Salida', 2, CURRENT_TIMESTAMP - INTERVAL '3 hours');

    PERFORM set_config('app.current_user_id', v_vend3::TEXT, TRUE);
    INSERT INTO venta_mostrador (cliente_id, vendedor_id, fecha_venta, total, estado, observaciones, creado_at)
    VALUES ((SELECT id FROM cliente WHERE documento = '10708090'), v_vend3, CURRENT_TIMESTAMP - INTERVAL '5 hours', 70000.00, 'COMPLETADA', 'Venta de mostrador', CURRENT_TIMESTAMP - INTERVAL '5 hours')
    RETURNING id INTO v_venta3;
    INSERT INTO detalle_venta (venta_id, pieza_id, cantidad, precio_unitario_historico, subtotal) VALUES
    (v_venta3, (SELECT id FROM pieza WHERE sku = 'ACC-009'), 2, 25000.00, 50000.00),
    (v_venta3, (SELECT id FROM pieza WHERE sku = 'ACC-007'), 1, 20000.00, 20000.00);
    UPDATE pieza SET stock_actual = stock_actual - 2 WHERE sku = 'ACC-009';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'ACC-009'), 'Salida', 2, CURRENT_TIMESTAMP - INTERVAL '5 hours');
    UPDATE pieza SET stock_actual = stock_actual - 1 WHERE sku = 'ACC-007';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'ACC-007'), 'Salida', 1, CURRENT_TIMESTAMP - INTERVAL '5 hours');

    PERFORM set_config('app.current_user_id', v_vend4::TEXT, TRUE);
    INSERT INTO venta_mostrador (cliente_id, vendedor_id, fecha_venta, total, estado, observaciones, creado_at)
    VALUES (NULL, v_vend4, CURRENT_TIMESTAMP - INTERVAL '2 days', 100000.00, 'COMPLETADA', 'Venta de mostrador - Consumidor Final', CURRENT_TIMESTAMP - INTERVAL '2 days')
    RETURNING id INTO v_venta4;
    INSERT INTO detalle_venta (venta_id, pieza_id, cantidad, precio_unitario_historico, subtotal) VALUES
    (v_venta4, (SELECT id FROM pieza WHERE sku = 'REP-018'), 1, 70000.00, 70000.00),
    (v_venta4, (SELECT id FROM pieza WHERE sku = 'ACC-003'), 1, 30000.00, 30000.00);
    UPDATE pieza SET stock_actual = stock_actual - 1 WHERE sku = 'REP-018';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-018'), 'Salida', 1, CURRENT_TIMESTAMP - INTERVAL '2 days');
    UPDATE pieza SET stock_actual = stock_actual - 1 WHERE sku = 'ACC-003';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'ACC-003'), 'Salida', 1, CURRENT_TIMESTAMP - INTERVAL '2 days');

    PERFORM set_config('app.current_user_id', v_vend5::TEXT, TRUE);
    INSERT INTO venta_mostrador (cliente_id, vendedor_id, fecha_venta, total, estado, observaciones, creado_at)
    VALUES ((SELECT id FROM cliente WHERE documento = '10901020'), v_vend5, CURRENT_TIMESTAMP - INTERVAL '3 days', 40000.00, 'COMPLETADA', 'Venta de mostrador', CURRENT_TIMESTAMP - INTERVAL '3 days')
    RETURNING id INTO v_venta5;
    INSERT INTO detalle_venta (venta_id, pieza_id, cantidad, precio_unitario_historico, subtotal) VALUES
    (v_venta5, (SELECT id FROM pieza WHERE sku = 'REP-009'), 2, 8000.00, 16000.00),
    (v_venta5, (SELECT id FROM pieza WHERE sku = 'REP-001'), 2, 12000.00, 24000.00);
    UPDATE pieza SET stock_actual = stock_actual - 2 WHERE sku = 'REP-009';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-009'), 'Salida', 2, CURRENT_TIMESTAMP - INTERVAL '3 days');
    UPDATE pieza SET stock_actual = stock_actual - 2 WHERE sku = 'REP-001';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-001'), 'Salida', 2, CURRENT_TIMESTAMP - INTERVAL '3 days');

    PERFORM set_config('app.current_user_id', v_vend6::TEXT, TRUE);
    INSERT INTO venta_mostrador (cliente_id, vendedor_id, fecha_venta, total, estado, observaciones, creado_at)
    VALUES ((SELECT id FROM cliente WHERE documento = '11002030'), v_vend6, CURRENT_TIMESTAMP - INTERVAL '6 days', 79000.00, 'COMPLETADA', 'Venta de mostrador', CURRENT_TIMESTAMP - INTERVAL '6 days')
    RETURNING id INTO v_venta6;
    INSERT INTO detalle_venta (venta_id, pieza_id, cantidad, precio_unitario_historico, subtotal) VALUES
    (v_venta6, (SELECT id FROM pieza WHERE sku = 'ACC-005'), 1, 55000.00, 55000.00),
    (v_venta6, (SELECT id FROM pieza WHERE sku = 'ACC-008'), 2, 12000.00, 24000.00);
    UPDATE pieza SET stock_actual = stock_actual - 1 WHERE sku = 'ACC-005';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'ACC-005'), 'Salida', 1, CURRENT_TIMESTAMP - INTERVAL '6 days');
    UPDATE pieza SET stock_actual = stock_actual - 2 WHERE sku = 'ACC-008';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'ACC-008'), 'Salida', 2, CURRENT_TIMESTAMP - INTERVAL '6 days');

    PERFORM set_config('app.current_user_id', v_vend1::TEXT, TRUE);
    INSERT INTO venta_mostrador (cliente_id, vendedor_id, fecha_venta, total, estado, observaciones, creado_at)
    VALUES ((SELECT id FROM cliente WHERE documento = '10405060'), v_vend1, CURRENT_TIMESTAMP - INTERVAL '15 days', 76000.00, 'COMPLETADA', 'Venta de mostrador', CURRENT_TIMESTAMP - INTERVAL '15 days')
    RETURNING id INTO v_venta7;
    INSERT INTO detalle_venta (venta_id, pieza_id, cantidad, precio_unitario_historico, subtotal) VALUES
    (v_venta7, (SELECT id FROM pieza WHERE sku = 'REP-010'), 1, 40000.00, 40000.00),
    (v_venta7, (SELECT id FROM pieza WHERE sku = 'REP-009'), 2, 8000.00, 16000.00),
    (v_venta7, (SELECT id FROM pieza WHERE sku = 'REP-019'), 1, 20000.00, 20000.00);
    UPDATE pieza SET stock_actual = stock_actual - 1 WHERE sku = 'REP-010';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-010'), 'Salida', 1, CURRENT_TIMESTAMP - INTERVAL '15 days');
    UPDATE pieza SET stock_actual = stock_actual - 2 WHERE sku = 'REP-009';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-009'), 'Salida', 2, CURRENT_TIMESTAMP - INTERVAL '15 days');
    UPDATE pieza SET stock_actual = stock_actual - 1 WHERE sku = 'REP-019';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-019'), 'Salida', 1, CURRENT_TIMESTAMP - INTERVAL '15 days');

    PERFORM set_config('app.current_user_id', v_vend2::TEXT, TRUE);
    INSERT INTO venta_mostrador (cliente_id, vendedor_id, fecha_venta, total, estado, observaciones, creado_at)
    VALUES ((SELECT id FROM cliente WHERE documento = '11204050'), v_vend2, CURRENT_TIMESTAMP - INTERVAL '24 days', 300000.00, 'COMPLETADA', 'Venta de mostrador', CURRENT_TIMESTAMP - INTERVAL '24 days')
    RETURNING id INTO v_venta8;
    INSERT INTO detalle_venta (venta_id, pieza_id, cantidad, precio_unitario_historico, subtotal) VALUES
    (v_venta8, (SELECT id FROM pieza WHERE sku = 'REP-023'), 2, 150000.00, 300000.00);
    UPDATE pieza SET stock_actual = stock_actual - 2 WHERE sku = 'REP-023';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-023'), 'Salida', 2, CURRENT_TIMESTAMP - INTERVAL '24 days');

    PERFORM set_config('app.current_user_id', v_vend3::TEXT, TRUE);
    INSERT INTO venta_mostrador (cliente_id, vendedor_id, fecha_venta, total, estado, observaciones, creado_at)
    VALUES (NULL, v_vend3, CURRENT_TIMESTAMP - INTERVAL '45 days', 84000.00, 'COMPLETADA', 'Venta de mostrador - Consumidor Final', CURRENT_TIMESTAMP - INTERVAL '45 days')
    RETURNING id INTO v_venta9;
    INSERT INTO detalle_venta (venta_id, pieza_id, cantidad, precio_unitario_historico, subtotal) VALUES
    (v_venta9, (SELECT id FROM pieza WHERE sku = 'REP-015'), 1, 60000.00, 60000.00),
    (v_venta9, (SELECT id FROM pieza WHERE sku = 'REP-027'), 3, 8000.00, 24000.00);
    UPDATE pieza SET stock_actual = stock_actual - 1 WHERE sku = 'REP-015';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-015'), 'Salida', 1, CURRENT_TIMESTAMP - INTERVAL '45 days');
    UPDATE pieza SET stock_actual = stock_actual - 3 WHERE sku = 'REP-027';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-027'), 'Salida', 3, CURRENT_TIMESTAMP - INTERVAL '45 days');

    PERFORM set_config('app.current_user_id', v_vend4::TEXT, TRUE);
    INSERT INTO venta_mostrador (cliente_id, vendedor_id, fecha_venta, total, estado, observaciones, creado_at)
    VALUES ((SELECT id FROM cliente WHERE documento = '10506070'), v_vend4, CURRENT_TIMESTAMP - INTERVAL '95 days', 208000.00, 'COMPLETADA', 'Venta de mostrador', CURRENT_TIMESTAMP - INTERVAL '95 days')
    RETURNING id INTO v_venta10;
    INSERT INTO detalle_venta (venta_id, pieza_id, cantidad, precio_unitario_historico, subtotal) VALUES
    (v_venta10, (SELECT id FROM pieza WHERE sku = 'ACC-004'), 1, 180000.00, 180000.00),
    (v_venta10, (SELECT id FROM pieza WHERE sku = 'REP-007'), 1, 28000.00, 28000.00);
    UPDATE pieza SET stock_actual = stock_actual - 1 WHERE sku = 'ACC-004';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'ACC-004'), 'Salida', 1, CURRENT_TIMESTAMP - INTERVAL '95 days');
    UPDATE pieza SET stock_actual = stock_actual - 1 WHERE sku = 'REP-007';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-007'), 'Salida', 1, CURRENT_TIMESTAMP - INTERVAL '95 days');

    PERFORM set_config('app.current_user_id', v_vend5::TEXT, TRUE);
    INSERT INTO venta_mostrador (cliente_id, vendedor_id, fecha_venta, total, estado, observaciones, creado_at)
    VALUES ((SELECT id FROM cliente WHERE documento = '11406070'), v_vend5, CURRENT_TIMESTAMP - INTERVAL '190 days', 250000.00, 'COMPLETADA', 'Venta de mostrador', CURRENT_TIMESTAMP - INTERVAL '190 days')
    RETURNING id INTO v_venta11;
    INSERT INTO detalle_venta (venta_id, pieza_id, cantidad, precio_unitario_historico, subtotal) VALUES
    (v_venta11, (SELECT id FROM pieza WHERE sku = 'REP-020'), 1, 170000.00, 170000.00),
    (v_venta11, (SELECT id FROM pieza WHERE sku = 'REP-005'), 2, 40000.00, 80000.00);
    UPDATE pieza SET stock_actual = stock_actual - 1 WHERE sku = 'REP-020';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-020'), 'Salida', 1, CURRENT_TIMESTAMP - INTERVAL '190 days');
    UPDATE pieza SET stock_actual = stock_actual - 2 WHERE sku = 'REP-005';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-005'), 'Salida', 2, CURRENT_TIMESTAMP - INTERVAL '190 days');

    PERFORM set_config('app.current_user_id', v_vend6::TEXT, TRUE);
    INSERT INTO venta_mostrador (cliente_id, vendedor_id, fecha_venta, total, estado, observaciones, creado_at)
    VALUES ((SELECT id FROM cliente WHERE documento = '11608090'), v_vend6, CURRENT_TIMESTAMP - INTERVAL '370 days', 120000.00, 'COMPLETADA', 'Venta de mostrador', CURRENT_TIMESTAMP - INTERVAL '370 days')
    RETURNING id INTO v_venta12;
    INSERT INTO detalle_venta (venta_id, pieza_id, cantidad, precio_unitario_historico, subtotal) VALUES
    (v_venta12, (SELECT id FROM pieza WHERE sku = 'ACC-006'), 1, 40000.00, 40000.00),
    (v_venta12, (SELECT id FROM pieza WHERE sku = 'REP-026'), 2, 40000.00, 80000.00);
    UPDATE pieza SET stock_actual = stock_actual - 1 WHERE sku = 'ACC-006';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'ACC-006'), 'Salida', 1, CURRENT_TIMESTAMP - INTERVAL '370 days');
    UPDATE pieza SET stock_actual = stock_actual - 2 WHERE sku = 'REP-026';
    INSERT INTO movimiento_inventario (pieza_id, tipo_movimiento, cantidad, creado_at) VALUES ((SELECT id FROM pieza WHERE sku = 'REP-026'), 'Salida', 2, CURRENT_TIMESTAMP - INTERVAL '370 days');

    PERFORM set_config('app.current_user_id', v_vend1::TEXT, TRUE);
    INSERT INTO venta_mostrador (cliente_id, vendedor_id, fecha_venta, total, estado, observaciones, creado_at)
    VALUES (NULL, v_vend1, CURRENT_TIMESTAMP - INTERVAL '4 days', 70000.00, 'ANULADA', 'Anulada antes del pago por solicitud del cliente', CURRENT_TIMESTAMP - INTERVAL '4 days')
    RETURNING id INTO v_venta13;
    INSERT INTO detalle_venta (venta_id, pieza_id, cantidad, precio_unitario_historico, subtotal) VALUES
    (v_venta13, (SELECT id FROM pieza WHERE sku = 'ACC-002'), 1, 70000.00, 70000.00);

    PERFORM set_config('app.current_user_id', v_vend2::TEXT, TRUE);
    INSERT INTO venta_mostrador (cliente_id, vendedor_id, fecha_venta, total, estado, observaciones, creado_at)
    VALUES ((SELECT id FROM cliente WHERE documento = '11103040'), v_vend2, CURRENT_TIMESTAMP - INTERVAL '9 days', 130000.00, 'ANULADA', 'Anulada antes del pago por solicitud del cliente', CURRENT_TIMESTAMP - INTERVAL '9 days')
    RETURNING id INTO v_venta14;
    INSERT INTO detalle_venta (venta_id, pieza_id, cantidad, precio_unitario_historico, subtotal) VALUES
    (v_venta14, (SELECT id FROM pieza WHERE sku = 'REP-024'), 1, 130000.00, 130000.00);

    PERFORM set_config('app.current_user_id', v_vend3::TEXT, TRUE);
    INSERT INTO venta_mostrador (cliente_id, vendedor_id, fecha_venta, total, estado, observaciones, creado_at)
    VALUES (NULL, v_vend3, CURRENT_TIMESTAMP - INTERVAL '33 days', 160000.00, 'ANULADA', 'Anulada antes del pago por solicitud del cliente', CURRENT_TIMESTAMP - INTERVAL '33 days')
    RETURNING id INTO v_venta15;
    INSERT INTO detalle_venta (venta_id, pieza_id, cantidad, precio_unitario_historico, subtotal) VALUES
    (v_venta15, (SELECT id FROM pieza WHERE sku = 'ACC-001'), 1, 160000.00, 160000.00);

    -- D. PAGOS Y CAJA (EFECTIVO por definición Scrum)
    PERFORM set_config('app.current_user_id', v_admin::TEXT, TRUE);

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (v_ot1, NULL, v_vend2, 'EFECTIVO', 194000.00, 'COMP-0001', CURRENT_TIMESTAMP - INTERVAL '5 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend2, 'INGRESO', 'Cobro OT #' || v_ot1 || ' - Yamaha FZ25', 'EFECTIVO', 194000.00, CURRENT_TIMESTAMP - INTERVAL '5 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (v_ot2, NULL, v_vend3, 'EFECTIVO', 80000.00, 'COMP-0002', CURRENT_TIMESTAMP - INTERVAL '45 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend3, 'INGRESO', 'Cobro OT #' || v_ot2 || ' - Bajaj Pulsar NS200', 'EFECTIVO', 80000.00, CURRENT_TIMESTAMP - INTERVAL '45 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (v_ot3, NULL, v_vend4, 'EFECTIVO', 112000.00, 'COMP-0003', CURRENT_TIMESTAMP - INTERVAL '12 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend4, 'INGRESO', 'Cobro OT #' || v_ot3 || ' - Honda CB190R', 'EFECTIVO', 112000.00, CURRENT_TIMESTAMP - INTERVAL '12 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (v_ot4, NULL, v_vend5, 'EFECTIVO', 133000.00, 'COMP-0004', CURRENT_TIMESTAMP - INTERVAL '18 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend5, 'INGRESO', 'Cobro OT #' || v_ot4 || ' - Suzuki Gixxer 150', 'EFECTIVO', 133000.00, CURRENT_TIMESTAMP - INTERVAL '18 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (v_ot5, NULL, v_vend6, 'EFECTIVO', 90000.00, 'COMP-0005', CURRENT_TIMESTAMP - INTERVAL '9 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend6, 'INGRESO', 'Cobro OT #' || v_ot5 || ' - Bajaj Pulsar 135', 'EFECTIVO', 90000.00, CURRENT_TIMESTAMP - INTERVAL '9 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (v_ot6, NULL, v_vend1, 'EFECTIVO', 75000.00, 'COMP-0006', CURRENT_TIMESTAMP - INTERVAL '98 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend1, 'INGRESO', 'Cobro OT #' || v_ot6 || ' - Suzuki GN 125', 'EFECTIVO', 75000.00, CURRENT_TIMESTAMP - INTERVAL '98 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (v_ot7, NULL, v_vend2, 'EFECTIVO', 210000.00, 'COMP-0007', CURRENT_TIMESTAMP - INTERVAL '16 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend2, 'INGRESO', 'Cobro OT #' || v_ot7 || ' - AKT NKD 125', 'EFECTIVO', 210000.00, CURRENT_TIMESTAMP - INTERVAL '16 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (v_ot8, NULL, v_vend3, 'EFECTIVO', 145000.00, 'COMP-0008', CURRENT_TIMESTAMP - INTERVAL '22 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend3, 'INGRESO', 'Cobro OT #' || v_ot8 || ' - Bajaj Boxer CT100', 'EFECTIVO', 145000.00, CURRENT_TIMESTAMP - INTERVAL '22 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (v_ot9, NULL, v_vend4, 'EFECTIVO', 117000.00, 'COMP-0009', CURRENT_TIMESTAMP - INTERVAL '13 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend4, 'INGRESO', 'Cobro OT #' || v_ot9 || ' - Yamaha BWS 125', 'EFECTIVO', 117000.00, CURRENT_TIMESTAMP - INTERVAL '13 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (v_ot10, NULL, v_vend5, 'EFECTIVO', 195000.00, 'COMP-0010', CURRENT_TIMESTAMP - INTERVAL '190 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend5, 'INGRESO', 'Cobro OT #' || v_ot10 || ' - Bajaj Pulsar NS150', 'EFECTIVO', 195000.00, CURRENT_TIMESTAMP - INTERVAL '190 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (v_ot11, NULL, v_vend6, 'EFECTIVO', 215000.00, 'COMP-0011', CURRENT_TIMESTAMP - INTERVAL '20 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend6, 'INGRESO', 'Cobro OT #' || v_ot11 || ' - Honda CB125F', 'EFECTIVO', 215000.00, CURRENT_TIMESTAMP - INTERVAL '20 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (v_ot12, NULL, v_vend1, 'EFECTIVO', 181000.00, 'COMP-0012', CURRENT_TIMESTAMP - INTERVAL '26 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend1, 'INGRESO', 'Cobro OT #' || v_ot12 || ' - Yamaha FZ 2.0', 'EFECTIVO', 181000.00, CURRENT_TIMESTAMP - INTERVAL '26 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (NULL, v_venta1, v_vend1, 'EFECTIVO', 230000.00, 'COMP-0013', CURRENT_TIMESTAMP - INTERVAL '2 hours') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend1, 'INGRESO', 'Venta mostrador #' || v_venta1, 'EFECTIVO', 230000.00, CURRENT_TIMESTAMP - INTERVAL '2 hours');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (NULL, v_venta2, v_vend2, 'EFECTIVO', 80000.00, 'COMP-0014', CURRENT_TIMESTAMP - INTERVAL '3 hours') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend2, 'INGRESO', 'Venta mostrador #' || v_venta2, 'EFECTIVO', 80000.00, CURRENT_TIMESTAMP - INTERVAL '3 hours');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (NULL, v_venta3, v_vend3, 'EFECTIVO', 70000.00, 'COMP-0015', CURRENT_TIMESTAMP - INTERVAL '5 hours') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend3, 'INGRESO', 'Venta mostrador #' || v_venta3, 'EFECTIVO', 70000.00, CURRENT_TIMESTAMP - INTERVAL '5 hours');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (NULL, v_venta4, v_vend4, 'EFECTIVO', 100000.00, 'COMP-0016', CURRENT_TIMESTAMP - INTERVAL '2 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend4, 'INGRESO', 'Venta mostrador #' || v_venta4, 'EFECTIVO', 100000.00, CURRENT_TIMESTAMP - INTERVAL '2 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (NULL, v_venta5, v_vend5, 'EFECTIVO', 40000.00, 'COMP-0017', CURRENT_TIMESTAMP - INTERVAL '3 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend5, 'INGRESO', 'Venta mostrador #' || v_venta5, 'EFECTIVO', 40000.00, CURRENT_TIMESTAMP - INTERVAL '3 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (NULL, v_venta6, v_vend6, 'EFECTIVO', 79000.00, 'COMP-0018', CURRENT_TIMESTAMP - INTERVAL '6 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend6, 'INGRESO', 'Venta mostrador #' || v_venta6, 'EFECTIVO', 79000.00, CURRENT_TIMESTAMP - INTERVAL '6 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (NULL, v_venta7, v_vend1, 'EFECTIVO', 76000.00, 'COMP-0019', CURRENT_TIMESTAMP - INTERVAL '15 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend1, 'INGRESO', 'Venta mostrador #' || v_venta7, 'EFECTIVO', 76000.00, CURRENT_TIMESTAMP - INTERVAL '15 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (NULL, v_venta8, v_vend2, 'EFECTIVO', 300000.00, 'COMP-0020', CURRENT_TIMESTAMP - INTERVAL '24 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend2, 'INGRESO', 'Venta mostrador #' || v_venta8, 'EFECTIVO', 300000.00, CURRENT_TIMESTAMP - INTERVAL '24 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (NULL, v_venta9, v_vend3, 'EFECTIVO', 84000.00, 'COMP-0021', CURRENT_TIMESTAMP - INTERVAL '45 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend3, 'INGRESO', 'Venta mostrador #' || v_venta9, 'EFECTIVO', 84000.00, CURRENT_TIMESTAMP - INTERVAL '45 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (NULL, v_venta10, v_vend4, 'EFECTIVO', 208000.00, 'COMP-0022', CURRENT_TIMESTAMP - INTERVAL '95 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend4, 'INGRESO', 'Venta mostrador #' || v_venta10, 'EFECTIVO', 208000.00, CURRENT_TIMESTAMP - INTERVAL '95 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (NULL, v_venta11, v_vend5, 'EFECTIVO', 250000.00, 'COMP-0023', CURRENT_TIMESTAMP - INTERVAL '190 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend5, 'INGRESO', 'Venta mostrador #' || v_venta11, 'EFECTIVO', 250000.00, CURRENT_TIMESTAMP - INTERVAL '190 days');

    INSERT INTO pago (orden_id, venta_id, usuario_id, metodo_pago, monto, referencia_comprobante, fecha_pago)
    VALUES (NULL, v_venta12, v_vend6, 'EFECTIVO', 120000.00, 'COMP-0024', CURRENT_TIMESTAMP - INTERVAL '370 days') RETURNING id INTO v_pago;
    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento)
    VALUES (v_pago, v_vend6, 'INGRESO', 'Venta mostrador #' || v_venta12, 'EFECTIVO', 120000.00, CURRENT_TIMESTAMP - INTERVAL '370 days');

    INSERT INTO mov_caja (pago_id, usuario_id, tipo_movimiento, concepto, metodo_pago, monto, fecha_movimiento) VALUES
    (NULL, v_vend1, 'INGRESO', 'Base inicial de apertura de caja diaria', 'EFECTIVO', 200000.00, CURRENT_TIMESTAMP - INTERVAL '6 hours'),
    (NULL, v_admin, 'EGRESO', 'Compra de insumos de limpieza y desengrasante', 'EFECTIVO', 35000.00, CURRENT_TIMESTAMP - INTERVAL '1 hours'),
    (NULL, v_admin, 'EGRESO', 'Mensajería urgente para recolección de repuestos', 'EFECTIVO', 18000.00, CURRENT_TIMESTAMP - INTERVAL '2 days'),
    (NULL, v_vend2, 'INGRESO', 'Base de caja del turno anterior', 'EFECTIVO', 150000.00, CURRENT_TIMESTAMP - INTERVAL '1 days'),
    (NULL, v_admin, 'EGRESO', 'Pago de servicio de energía del taller', 'EFECTIVO', 280000.00, CURRENT_TIMESTAMP - INTERVAL '8 days'),
    (NULL, v_admin, 'EGRESO', 'Compra de herramientas menores', 'EFECTIVO', 95000.00, CURRENT_TIMESTAMP - INTERVAL '20 days'),
    (NULL, v_admin, 'EGRESO', 'Recolección de aceite usado', 'EFECTIVO', 40000.00, CURRENT_TIMESTAMP - INTERVAL '35 days'),
    (NULL, v_admin, 'EGRESO', 'Pago de internet y telefonía', 'EFECTIVO', 110000.00, CURRENT_TIMESTAMP - INTERVAL '40 days'),
    (NULL, v_admin, 'EGRESO', 'Mantenimiento del compresor', 'EFECTIVO', 120000.00, CURRENT_TIMESTAMP - INTERVAL '100 days');

    -- E. TAREAS
    INSERT INTO tarea (asignado_a_id, creado_por_id, reasignado_de_id, orden_id, titulo, descripcion, prioridad, estado, fecha_programada) VALUES
    (v_mec1, v_admin, NULL, v_ot19, 'Ejecutar reparación Bajaj Pulsar 180', 'Falla de encendido: revisión de bobina y bujía.', 'ALTA', 'EN_PROCESO', CURRENT_DATE),
    (v_mec2, v_admin, NULL, v_ot20, 'Ejecutar reparación AKT Dynamic 125', 'Clutch patinando: cambio de discos y aceite sintético.', 'MEDIA', 'EN_PROCESO', CURRENT_DATE),
    (v_mec3, v_admin, NULL, v_ot21, 'Ejecutar reparación Bajaj Boxer CT100', 'Moto no carga batería: cambio de regulador.', 'BAJA', 'EN_PROCESO', CURRENT_DATE),
    (v_mec1, v_admin, v_mec2, v_ot13, 'Atender reclamo de garantía Honda CB190R', 'Reemplazo sin costo por reclamo válido de garantía sobre la orden anterior.', 'ALTA', 'PENDIENTE', CURRENT_DATE),
    (v_mec2, v_admin, v_mec3, v_ot14, 'Atender reclamo de garantía AKT NKD 125', 'Reemplazo sin costo por reclamo válido de garantía sobre la orden anterior.', 'MEDIA', 'PENDIENTE', CURRENT_DATE),
    (v_mec3, v_admin, v_mec4, v_ot15, 'Atender reclamo de garantía Honda CB125F', 'Reemplazo sin costo por reclamo válido de garantía sobre la orden anterior.', 'BAJA', 'PENDIENTE', CURRENT_DATE),
    (v_mec4, v_admin, NULL, v_ot22, 'Diagnóstico inicial Yamaha FZ25', 'Ruido metálico en rueda delantera y revisión pre-viaje.', 'ALTA', 'PENDIENTE', CURRENT_DATE),
    (v_mec5, v_admin, NULL, v_ot23, 'Diagnóstico inicial Bajaj Pulsar NS200', 'Pérdida de potencia en subida; pendiente diagnóstico.', 'MEDIA', 'PENDIENTE', CURRENT_DATE),
    (v_mec6, v_admin, NULL, v_ot24, 'Instalar repuesto al llegar Honda CB190R', 'Cambio de batería a la espera de repuesto (agotado).', 'BAJA', 'PENDIENTE', CURRENT_DATE),
    (v_mec1, v_admin, NULL, v_ot1, 'Prueba de ruta y checklist final Yamaha FZ25', 'Mantenimiento preventivo de frenos y cambio de kit de arrastre.', 'ALTA', 'COMPLETADA', CURRENT_DATE - 5),
    (v_mec2, v_admin, NULL, v_ot2, 'Prueba de ruta y checklist final Bajaj Pulsar NS200', 'Cambio de aceite, filtro y revisión de pastillas.', 'MEDIA', 'COMPLETADA', CURRENT_DATE - 45),
    (v_mec3, v_admin, NULL, v_ot3, 'Prueba de ruta y checklist final Honda CB190R', 'Falla de encendido: revisión de bobina y bujía.', 'BAJA', 'COMPLETADA', CURRENT_DATE - 12),
    (v_mec1, v_admin, NULL, v_ot25, 'Preparar repuestos Suzuki Gixxer 150', 'Cambio de aceite, filtro y revisión de pastillas.', 'ALTA', 'CANCELADA', CURRENT_DATE - 3),
    (v_mec2, v_admin, NULL, v_ot26, 'Preparar repuestos Bajaj Pulsar 135', 'Cambio de bandas traseras y guaya de freno.', 'MEDIA', 'CANCELADA', CURRENT_DATE - 12),
    (v_mec3, v_admin, NULL, v_ot27, 'Preparar repuestos Suzuki GN 125', 'Cambio de llanta trasera y revisión de frenos.', 'BAJA', 'CANCELADA', CURRENT_DATE - 21);

    RAISE NOTICE 'Seed operativo consolidado S4-T01 cargado exitosamente.';
END $$;


-- ============================================================================
-- INTEGRACIÓN DE IMÁGENES DE INVENTARIO (CLOUDINARY)
-- Garantiza columna nullable, restricción HTTPS de Cloudinary y URLs semilla
-- ============================================================================

ALTER TABLE pieza
    ADD COLUMN IF NOT EXISTS imagen_url TEXT;

UPDATE pieza
SET imagen_url = NULL
WHERE imagen_url IS NOT NULL AND BTRIM(imagen_url) = '';

ALTER TABLE pieza DROP CONSTRAINT IF EXISTS chk_pieza_imagen_url;
ALTER TABLE pieza
    ADD CONSTRAINT chk_pieza_imagen_url
    CHECK (
        imagen_url IS NULL
        OR imagen_url ~ '^https://res\.cloudinary\.com/[A-Za-z0-9_-]+/image/upload/[^\s]+$'
    );

WITH imagenes_catalogo (sku, imagen_url) AS (
    VALUES
        ('ACC-001', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308045/wuwmdjwo4bhyebzmgqxi.webp'),
        ('ACC-002', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308048/tu8gklpxur1zfvkw4jx5.webp'),
        ('ACC-003', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308049/umg5ontg2j3ehnylhkzt.webp'),
        ('ACC-004', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308051/axfck3eldycbj4uwejgg.webp'),
        ('ACC-005', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308043/dovix0up6lgjytacy8xq.png'),
        ('ACC-006', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308053/dl8d8ecdkxeuqjmelakp.webp'),
        ('ACC-007', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308055/xr7j17chn0yta8wziqcj.webp'),
        ('ACC-008', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308038/y3j9kyiu3fscq2df36ft.jpg'),
        ('ACC-009', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308057/oy4uhrrnjsmcdl2i8prc.webp'),
        ('REP-001', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308085/ykpeknjymoycovrfl6yx.webp'),
        ('REP-002', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308059/uk1igrc3hsa09jdcmh4v.jpg'),
        ('REP-003', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308063/gxom5pikwtorkhuvmci2.jpg'),
        ('REP-004', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308083/xzcyet0gxi6e5urg8cq5.png'),
        ('REP-005', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308087/sv69szi9hpk9jafl8wmc.webp'),
        ('REP-006', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308064/z3ykkxmrbxfsyae3obqw.jpg'),
        ('REP-007', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308090/m11smlpnlrngnwajojsi.webp'),
        ('REP-008', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308091/s699vhtrl491flozy7kf.webp'),
        ('REP-009', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308093/pcxohamkxfybg5yj771g.webp'),
        ('REP-010', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308066/zkmvjwqp80xhobknjszl.jpg'),
        ('REP-011', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308067/d3myvvjw18ktha7tfira.jpg'),
        ('REP-012', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308069/mang0qxbvd3xdlopbfex.jpg'),
        ('REP-013', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308070/rlixhhbrgpuvf1pp5cle.jpg'),
        ('REP-014', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308072/kbecsnaa5uggm2nufhav.jpg'),
        ('REP-015', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308074/fxqvzwei3tssjdx5lzer.jpg'),
        ('REP-016', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308095/rja8f18yxosk96nvfia4.webp'),
        ('REP-017', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308076/qivgl5hzmimrls8w7zgm.jpg'),
        ('REP-018', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308097/d8v5zxe4orsqguvk42na.webp'),
        ('REP-019', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308099/ibbymcvjviwta8jcr1ok.webp'),
        ('REP-020', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308078/y6oqldiv7xskzdrxtz0o.jpg'),
        ('REP-021', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308079/ph0cojavz9bklogs7bhf.jpg'),
        ('REP-022', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308100/qtbm7nahxsnask5zq2fo.webp'),
        ('REP-023', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308102/fi0zpp6lkmp4yb4ghs7s.webp'),
        ('REP-024', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308103/cixwtnrk0ovsp3dbrdaw.webp'),
        ('REP-025', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308104/zidevgg01j2xamsnsedz.webp'),
        ('REP-026', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308106/jw7xt1dtiwrpqhgp6vdr.webp'),
        ('REP-027', 'https://res.cloudinary.com/ss5hg3g2/image/upload/v1797308107/gdtt8qln91wwn3vzjpdh.webp')
)
UPDATE pieza p
SET imagen_url = ic.imagen_url
FROM imagenes_catalogo ic
WHERE p.sku = ic.sku;
COMMIT;