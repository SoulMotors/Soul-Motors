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

CREATE UNIQUE INDEX IF NOT EXISTS uq_usuario_correo
    ON usuario(correo) WHERE correo IS NOT NULL;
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
    CHECK (stock_maximo IS NULL OR stock_maximo >= stock_actual);

-- 3. Brecha #6: Prioridad, kilometraje y cronómetro real en orden_trabajo
ALTER TABLE orden_trabajo
    ADD COLUMN IF NOT EXISTS prioridad VARCHAR(15) NOT NULL DEFAULT 'MEDIA',
    ADD COLUMN IF NOT EXISTS kilometraje_ingreso INT NULL,
    ADD COLUMN IF NOT EXISTS tiempo_trabajado_min INT NOT NULL DEFAULT 0,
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

-- 4. Brecha #8: Urgencia en solicitudes de repuestos (detalle_orden)
ALTER TABLE detalle_orden
    ADD COLUMN IF NOT EXISTS urgencia VARCHAR(10) NOT NULL DEFAULT 'MEDIA';

ALTER TABLE detalle_orden DROP CONSTRAINT IF EXISTS chk_detalle_orden_urgencia;
ALTER TABLE detalle_orden
    ADD CONSTRAINT chk_detalle_orden_urgencia
    CHECK (urgencia IN ('BAJA', 'MEDIA', 'ALTA'));

-- 5. Enriquecer registros semilla existentes (sin alterar IDs ni contraseñas)
UPDATE usuario SET
    correo = 'admin@soulmotors.co',
    cedula = '1000000001',
    telefono = '3001000001',
    horas_laborales_sem = 48,
    cargo = 'Administrador General',
    especialidad = 'Gestión Integral y Operaciones'
WHERE username = 'admin';

UPDATE usuario SET
    correo = 'mecanico1@soulmotors.co',
    cedula = '1000000002',
    telefono = '3001000002',
    horas_laborales_sem = 48,
    cargo = 'Técnico Mecánico Senior',
    especialidad = 'Motor, Frenos y Transmisión'
WHERE username = 'empleado1';

UPDATE usuario SET
    correo = 'gerente@soulmotors.co',
    cedula = '1000000003',
    telefono = '3001000003',
    horas_laborales_sem = 40,
    cargo = 'Gerente General',
    especialidad = 'Dirección Estratégica y BI'
WHERE username = 'gerente1';

UPDATE usuario SET
    correo = 'vendedor@soulmotors.co',
    cedula = '1000000004',
    telefono = '3001000004',
    horas_laborales_sem = 48,
    cargo = 'Asesor Comercial y Caja',
    especialidad = 'Ventas Mostrador y Recepción'
WHERE username = 'vendedor1';

UPDATE pieza SET
    stock_maximo = 30,
    sistema = 'FRENOS'
WHERE sku = 'REP-001';

UPDATE pieza SET
    stock_maximo = 15,
    sistema = 'GENERAL'
WHERE sku = 'ACC-001';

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


-- ==========================================
-- DATOS SEMILLA (DINÁMICOS SIN IDs QUEMADOS)
-- ==========================================

-- Hash BCrypt real correspondiente a: "SoulMotors2026*"
INSERT INTO usuario (nombre, rol, username, password) VALUES
('Admin General', 'ADMINISTRADOR', 'admin', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe'),
('Mecánico Juan', 'MECANICO', 'empleado1', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe'),
('Gerente General', 'GERENTE', 'gerente1', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe'),
('Vendedor Mostrador', 'VENDEDOR', 'vendedor1', '$2a$10$3aPn0nxkbPeaqrpa2Nqcyuox34MrI7sobtj4H.l6Bqopi5KD7GyJe')
ON CONFLICT (username) DO NOTHING;

INSERT INTO cliente (documento, nombre, telefono) VALUES
('10101010', 'Carlos Pérez', '3001234567')
ON CONFLICT (documento) DO NOTHING;

INSERT INTO vehiculo (cliente_id, placa, marca, modelo)
SELECT id, 'AAA123', 'Yamaha', 'FZ25'
FROM cliente WHERE documento = '10101010'
ON CONFLICT (placa) DO NOTHING;

INSERT INTO proveedor (nit, nombre, telefono, email, direccion, tiempo_entrega_dias) VALUES
('900123456-1', 'Distribuidora Motopartes S.A.S.', '3105550199', 'ventas@motopartes.com', 'Calle 13 # 24-50, Bogotá', 2),
('800987654-2', 'Importadora Yamaha & Racing', '3204448877', 'pedidos@yamaharacing.co', 'Av. Boyacá # 68-12, Bogotá', 0)
ON CONFLICT (nit) DO NOTHING;

INSERT INTO pieza (sku, nombre, categoria, precio_venta, stock_actual, stock_minimo) VALUES
('REP-001', 'Pastillas de Freno', 'Repuesto', 45000.00, 10, 2),
('ACC-001', 'Casco Integral', 'Accesorio', 120000.00, 5, 1)
ON CONFLICT (sku) DO NOTHING;

INSERT INTO pieza_proveedor (pieza_id, proveedor_id, prioridad, costo_pactado)
SELECT p.id, pr.id, 1, 28000.00
FROM pieza p, proveedor pr
WHERE p.sku = 'REP-001' AND pr.nit = '900123456-1'
ON CONFLICT (pieza_id, proveedor_id) DO NOTHING;

INSERT INTO pieza_proveedor (pieza_id, proveedor_id, prioridad, costo_pactado)
SELECT p.id, pr.id, 2, 31000.00
FROM pieza p, proveedor pr
WHERE p.sku = 'REP-001' AND pr.nit = '800987654-2'
ON CONFLICT (pieza_id, proveedor_id) DO NOTHING;