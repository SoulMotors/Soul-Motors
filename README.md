# Soul Motors — Sistema de Gestión en la Nube para Taller y Venta de Piezas de Motocicletas

**Versión:** 1.0 (MVP)  
**Identificador de Especificación:** SRS-TM-001  
**Arquitectura:** Cliente-Servidor 100 % en la Nube (Vue 3 + Java 21 / Spring Boot 3 + PostgreSQL 17)

---

## Tabla de Contenidos

1. [Descripción General](#1-descripción-general)
2. [Arquitectura y Stack Tecnológico](#2-arquitectura-y-stack-tecnológico)
3. [Roles y Control de Acceso](#3-roles-y-control-de-acceso)
4. [Estructura del Repositorio](#4-estructura-del-repositorio)
5. [Arquitectura de Base de Datos (PostgreSQL / Neon)](#5-arquitectura-de-base-de-datos-postgresql--neon)
6. [Variables de Entorno](#6-variables-de-entorno)
7. [Guía de Instalación y Despliegue (Orden Estricto)](#7-guía-de-instalación-y-despliegue-orden-estricto)
8. [Datos Semilla y Credenciales de Prueba](#8-datos-semilla-y-credenciales-de-prueba)
9. [Flujo de Trabajo con Git](#9-flujo-de-trabajo-con-git)
10. [Equipo de Desarrollo](#10-equipo-de-desarrollo)

---

## 1. Descripción General

**Soul Motors** es una plataforma web orientada a la gestión operativa, comercial y analítica de talleres de motocicletas y venta de repuestos/accesorios. El sistema centraliza en la nube el ciclo de vida de las órdenes de trabajo, el control transaccional de inventario, el abastecimiento con proveedores (incluyendo reasignación ante incumplimientos), la emisión de certificados de garantía con checklist técnico de entrega, las ventas de mostrador, el arqueo de caja y un módulo de Inteligencia de Negocios (BI) para la toma de decisiones gerenciales.

### Módulos Principales
- **Autenticación y Seguridad:** Inicio de sesión basado en JWT (HMAC-SHA256) y contraseñas cifradas con BCrypt.
- **Clientes y Motocicletas:** Registro de propietarios y relación 1:N con vehículos mediante placa única normalizada.
- **Catálogo de Piezas e Inventario:** Gestión de repuestos y accesorios, clasificación por sistema mecánico, alertas de stock mínimo/agotado y bitácora inmutable de movimientos.
- **Proveedores y Abastecimiento:** Directorio de proveedores con prioridades por pieza (Principal y Alternativos) y flujo de pedidos con reasignación atómica ante incumplimientos.
- **Órdenes de Trabajo (OT) y Tareas:** Ciclo de 6 estados, cronómetro de tiempo trabajado, solicitud y aprobación de repuestos con descuento atómico, reverso automático por cancelación y asignación de tareas por menor carga laboral.
- **Sistema de Garantías:** Certificados 1:1 vinculados a la OT con cobertura por días y kilometraje, 5 controles técnicos de entrega y soporte para OTs hijas por reclamo a costo cero.
- **Ventas de Mostrador, Pagos y Caja:** Facturación directa (incluyendo soporte para Consumidor Final), pagos con arco exclusivo (OT o Venta) y trazabilidad de ingresos/egresos en caja.
- **Inteligencia de Negocios (BI) y Auditoría:** 9 vistas analíticas con granularidad configurable (`DIA`, `SEMANA`, `MES`, `TRIMESTRE`, `ANIO`) y registro automático de auditoría en formato `JSONB`.

---

## 2. Arquitectura y Stack Tecnológico

El sistema opera bajo una arquitectura desacoplada en 3 niveles físicos desplegados en la nube:

| Capa | Tecnología Principal | Infraestructura | Responsabilidad |
| :--- | :--- | :--- | :--- |
| **Frontend (SPA)** | Vue 3 (Composition API, Vue Router, Axios, Vite) | Vercel | Interfaz responsiva (móvil, tablet y escritorio) con soporte de Tema Claro y Tema Oscuro. |
| **Backend (API REST)** | Java 21 LTS, Spring Boot 3, Spring Security + JWT, Spring Data JPA | Render (Docker) | Reglas de negocio, seguridad por roles, exposición de endpoints REST y monitoreo vía `/api/health`. |
| **Base de Datos** | PostgreSQL 17 Serverless (PL/pgSQL, Triggers, Vistas SQL) | Neon (SSL) | Persistencia relacional normalizada (3FN), integridad transaccional ACID, auditoría y vistas BI. |
| **Continuidad** | HTTP Ping programado | cron-job.org | Monitoreo periódico al endpoint `/api/health` para mitigar el apagado en frío del plan gratuito. |

---

## 3. Roles y Control de Acceso

El sistema implementa control de acceso basado en roles (RBAC) validado tanto en la capa de seguridad de Spring Boot como en funciones críticas de PostgreSQL:

| Rol | Alcance Operativo |
| :--- | :--- |
| `ADMINISTRADOR` | Gestión operativa completa: usuarios, inventario, aprobación de repuestos en OT, proveedores, reasignación de pedidos, cancelaciones, caja y auditoría. |
| `GERENTE` | Perfil estratégico de **solo lectura**: acceso a dashboards ejecutivos de BI (P&L, rotación, rendimiento comercial, garantías, arqueo de caja) y exportación de reportes. |
| `MECANICO` | Acceso exclusivo a sus órdenes de trabajo asignadas, cronómetro, solicitud de repuestos, diligenciamiento del checklist técnico de garantía y bandeja de tareas diarias. |
| `VENDEDOR` | Gestión de clientes y vehículos, consulta de catálogo, registro de ventas de mostrador, registro de pagos y consulta de su propio historial comercial. |

---

## 4. Estructura del Repositorio

```text
Soul-Motors/
├── Docs/                                   # Documentación oficial (SRS v1.0, modelos MER/Relacional)
├── soulmotors-api/                         # Backend en Java 21 / Spring Boot 3
│   ├── database/
│   │   └── scripts/
│   │       └── schema_and_seed.sql         # Script maestro consolidado (DDL, Triggers, Funciones, Vistas BI y Seed)
│   ├── src/
│   │   └── main/
│   │       ├── java/com/soulmotors/        # Controladores, Servicios, Repositorios, Entidades y Seguridad
│   │       └── resources/
│   │           └── application.properties  # Configuración basada en variables de entorno
│   ├── Dockerfile                          # Definición de imagen para despliegue en Render
│   └── pom.xml                             # Dependencias Maven
└── vue-project/                            # Frontend SPA en Vue 3 + Vite (desplegado en Vercel)
    ├── src/
    ├── package.json
    └── vite.config.js
```

---

## 5. Arquitectura de Base de Datos (PostgreSQL / Neon)

El esquema relacional está diseñado en Tercera Forma Normal (3FN) y centralizado en `soulmotors-api/database/scripts/schema_and_seed.sql`. Todas las tablas incorporan columnas de auditoría temporal (`creado_at` y `actualizado_at`) gestionadas mediante el trigger genérico `actualizar_timestamp()`.

### 5.1 Tablas del Esquema (18 Tablas Activas)

1. **Seguridad y Auditoría:** `usuario`, `registro_auditoria`
2. **Clientes y Vehículos:** `cliente`, `vehiculo`
3. **Inventario y Proveedores:** `pieza`, `proveedor`, `pieza_proveedor`, `movimiento_inventario`, `pedido_proveedor`, `detalle_pedido_proveedor`
4. **Taller y Garantías:** `orden_trabajo`, `detalle_orden`, `garantia_orden`, `tarea`
5. **Comercial y Finanzas:** `venta_mostrador`, `detalle_venta`, `pago`, `mov_caja`

### 5.2 Reglas de Integridad y Lógica Transaccional (PL/pgSQL)

- **`fn_aprobar_pieza_orden(p_detalle_id, p_admin_id)`:** Ejecuta bloqueo pesimista (`FOR UPDATE`) sobre `pieza`, valida rol `ADMINISTRADOR` activo, verifica stock disponible, descuenta inventario, congela `precio_unitario_historico`, inserta la salida en `movimiento_inventario` y registra auditoría.
- **`trg_reverso_cancelacion_ot` / `fn_reverso_cancelacion_ot()`:** Trigger que, al pasar una `orden_trabajo` a estado `CANCELADA`, revierte automáticamente al inventario todas las piezas en estado `APROBADA`, actualiza su estado a `REVERTIDA` y deja traza contable y de auditoría.
- **`fn_reasignar_pedido_proveedor(...)`:** Realiza el traspaso atómico (`FOR UPDATE`) de un pedido incumplido hacia un proveedor alternativo activo, recalcula costos pactados desde `pieza_proveedor`, estima la nueva fecha de entrega y registra el evento en `registro_auditoria`.
- **`fn_obtener_empleado_menor_carga(...)`:** Retorna los empleados activos filtrados por rol, ordenados por menor carga operativa integral (`tareas_activas_dia` + `ordenes_activas`).
- **`fn_validar_vigencia_garantia(...)`:** Evalúa la vigencia de una garantía contrastando fecha actual y kilometraje contra los límites de cobertura.
- **`fn_audit_log_generico()`:** Registra operaciones `INSERT`, `UPDATE` y `DELETE` sobre las tablas críticas en `registro_auditoria` con detalle en `JSONB`.
- **Restricciones Clave:** Arco exclusivo en `pago` (`orden_id` XOR `venta_id`), índice único parcial en `mov_caja(pago_id)` para evitar cobros duplicados, restricción `DEFERRABLE INITIALLY DEFERRED` en prioridades de `pieza_proveedor`, y `CHECK` de stock no negativo.

### 5.3 Vistas Analíticas de BI (9 Vistas)

Todas las vistas temporales soportan agrupación por `DIA`, `SEMANA`, `MES`, `TRIMESTRE` y `ANIO`:

- `vw_bi_ingresos_pnl`
- `vw_bi_ventas_vendedor`
- `vw_bi_rotacion_ritmo_piezas`
- `vw_bi_top_piezas`
- `vw_bi_tasa_garantias`
- `vw_bi_cumplimiento_proveedores`
- `vw_bi_arqueo_caja`
- `vw_bi_conteo_estados`
- `vw_bi_alertas_stock` (incluye cálculo de `ritmo_compra_semanal`)

---

## 6. Variables de Entorno

Por seguridad, ninguna credencial real debe almacenarse en el control de versiones.

### Backend (`soulmotors-api` en Render / Local)

| Variable | Descripción | Ejemplo |
| :--- | :--- | :--- |
| `DB_URL` | Cadena JDBC hacia PostgreSQL en Neon con SSL obligatorio | `jdbc:postgresql://<host-neon>/neondb?sslmode=require` |
| `DB_USER` | Usuario propietario de la base de datos en Neon | `neondb_owner` |
| `DB_PASSWORD` | Contraseña del usuario de base de datos | `<clave-segura>` |
| `JWT_SECRET` | Clave secreta para firma HMAC-SHA256 (mínimo 32 caracteres) | `<cadena-aleatoria-32-chars-min>` |
| `CORS_ORIGINS` | Orígenes permitidos separados por coma (sin barra `/` final) | `https://tu-app.vercel.app,http://localhost:5173` |

### Frontend (`vue-project` en Vercel / Local)

| Variable | Descripción | Ejemplo |
| :--- | :--- | :--- |
| `VITE_API_URL` | URL base del backend terminada en `/api` | `https://soul-motors-api.onrender.com/api` |

---

## 7. Guía de Instalación y Despliegue (Orden Estricto)

El backend utiliza `spring.jpa.hibernate.ddl-auto=validate`. Por esta razón, el despliegue debe ejecutarse estrictamente de atrás hacia adelante: **Base de Datos -> Backend -> Frontend -> Cierre CORS**.

### Paso 1: Despliegue de Base de Datos (Neon)
1. Crear un proyecto PostgreSQL 17 en Neon (región recomendada: AWS US East).
2. Abrir el **SQL Editor** de Neon sobre la base de datos `neondb`.
3. Ejecutar el script maestro `soulmotors-api/database/scripts/schema_and_seed.sql`.
4. Verificar la creación de las 18 tablas, las 9 vistas `vw_bi_*`, las funciones PL/pgSQL y los datos semilla.
5. Obtener los datos de conexión desde **Dashboard -> Connection Details** para construir `DB_URL`, `DB_USER` y `DB_PASSWORD`.

### Paso 2: Despliegue del Backend (Render / Docker)
1. En Render, crear un nuevo **Web Service** conectado al repositorio.
2. Configurar los parámetros del servicio:
   - **Branch:** `develop` (o `main` para producción)
   - **Root Directory:** `soulmotors-api`
   - **Runtime:** `Docker`
3. Cargar las variables de entorno definidas en la [Sección 6](#6-variables-de-entorno).
4. Desplegar y verificar el estado del servicio accediendo a:
   ```text
   GET https://<tu-servicio>.onrender.com/api/health
   ```
   Respuesta esperada:
   ```json
   {
     "status": "UP",
     "service": "Soul Motors API"
   }
   ```

### Paso 3: Despliegue del Frontend (Vercel)
1. En Vercel, importar el repositorio seleccionando:
   - **Root Directory:** `vue-project`
   - **Framework Preset:** `Vite`
2. Configurar la variable de entorno `VITE_API_URL` apuntando a la URL pública de Render terminada en `/api`.
3. Ejecutar el despliegue.

### Paso 4: Cierre de CORS
1. Regresar al panel de variables de entorno en Render.
2. Actualizar `CORS_ORIGINS` incluyendo la URL definitiva de Vercel sin barra inclinada al final.
3. Guardar cambios para reiniciar el contenedor con la política CORS actualizada.

---

## 8. Datos Semilla y Credenciales de Prueba

El script `schema_and_seed.sql` carga un conjunto consolidado de datos de prueba idempotentes (sin IDs quemados) que incluye usuarios, clientes, motocicletas, catálogo de piezas, proveedores, pedidos reasignados, órdenes de trabajo en los 6 estados, garantías, ventas de mostrador, pagos, caja y tareas.

Todos los usuarios semilla comparten la contraseña de pruebas **`SoulMotors2026*`** (almacenada con hash BCrypt):

| Usuario (`username`) | Rol | Correo Electrónico |
| :--- | :--- | :--- |
| `admin` | `ADMINISTRADOR` | `admin@soulmotors.co` |
| `gerente1` | `GERENTE` | `gerente@soulmotors.co` |
| `empleado1` | `MECANICO` | `mecanico1@soulmotors.co` |
| `vendedor1` | `VENDEDOR` | `vendedor@soulmotors.co` |

*Nota: Estas credenciales son exclusivas para entornos de desarrollo y pruebas UAT. Deben rotarse o deshabilitarse antes de operar en un entorno productivo real.*

---

## 9. Flujo de Trabajo con Git

- **`main`:** Rama estable de producción.
- **`develop`:** Rama principal de integración continua de sprints.
- **Ramas de trabajo:** Toda funcionalidad o corrección se desarrolla en ramas aisladas creadas desde `develop` siguiendo las convenciones `feat/<alcance>-<descripcion>` o `fix/<alcance>-<descripcion>`.
- **Regla de despliegue BD -> Backend:** Todo cambio en `schema_and_seed.sql` debe aplicarse de forma aditiva y validarse en Neon antes de fusionar entidades JPA modificadas en `develop`, para garantizar compatibilidad con `ddl-auto=validate`.

---

## 10. Equipo de Desarrollo

| Integrante | Rol en el Proyecto | Responsabilidad Principal |
| :--- | :--- | :--- |
| **Josue** | Product Owner | Priorización de backlog, validación de incrementos y aprobación UAT. |
| **Yohely** | Scrum Master / Project Manager | Facilitación de ceremonias Scrum, seguimiento y gestión de impedimentos. |
| **Luisa** | Backend 1 (Java 21 / Render) | Autenticación JWT, clientes, vehículos, órdenes de trabajo, garantías, tareas y Docker/Render. |
| **Neyer** | Backend 2 (Java 21 / Render) | Inventario, proveedores, pedidos, ventas de mostrador, pagos, caja y endpoints de BI. |
| **Leider** | Base de Datos (PostgreSQL / Neon) | Modelado relacional (18 tablas), funciones ACID, triggers de auditoría/reverso, vistas BI y seed. |
| **Jhon** | Frontend (Vue 3 / Vercel) | Diseño responsivo, temas Claro/Oscuro, consumo de API REST y vistas por rol. |