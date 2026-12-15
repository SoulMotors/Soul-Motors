# Soul Motors

**Sistema web de gestión de talleres de motocicletas y venta de repuestos y accesorios**

**Versión funcional:** MVP 1.0 · cierre de integración y QA (diciembre de 2026)  
**Especificación de referencia:** SRS-TM-001  
**Rama de integración:** `develop`  
**Aplicación de demostración:** [Soul Motors](https://soul-motors.vercel.app/login)

Soul Motors centraliza la operación de un taller de motocicletas, desde el registro del cliente y el ingreso del vehículo hasta la reparación, el control de repuestos, la garantía, el cobro y la entrega. También incluye ventas de mostrador, abastecimiento, tareas, caja, auditoría e indicadores para la toma de decisiones.

La interfaz está diseñada principalmente para **computadores de escritorio y portátiles**, con temas claro y oscuro. No se declara compatibilidad funcional completa con dispositivos móviles.

> Este README describe el alcance integrado en `develop` y distingue las mejoras pendientes de fusión. No equivale a una certificación de producción ni a una ejecución de pruebas UAT.

## Contenido

1. [Alcance funcional](#1-alcance-funcional)
2. [Roles y permisos](#2-roles-y-permisos)
3. [Arquitectura y tecnologías](#3-arquitectura-y-tecnologías)
4. [Estructura del repositorio](#4-estructura-del-repositorio)
5. [Base de datos](#5-base-de-datos)
6. [Configuración del entorno](#6-configuración-del-entorno)
7. [Instalación local](#7-instalación-local)
8. [Despliegue en la nube](#8-despliegue-en-la-nube)
9. [API y reglas de negocio](#9-api-y-reglas-de-negocio)
10. [Pruebas y estado de integración](#10-pruebas-y-estado-de-integración)
11. [Flujo de trabajo y equipo](#11-flujo-de-trabajo-y-equipo)

## 1. Alcance funcional

| Módulo | Capacidades |
| --- | --- |
| Autenticación y usuarios | Inicio de sesión con JWT, contraseñas con hash BCrypt, perfiles por rol, gestión administrativa de credenciales y datos de trabajadores. |
| Clientes y motocicletas | Registro y consulta de clientes, múltiples vehículos por propietario, búsqueda por placa e historial asociado. |
| Agenda de citas | Programación de citas persistidas en PostgreSQL, vinculación opcional a un vehículo registrado, observaciones, estados, validación de duplicados y auditoría. |
| Órdenes de trabajo | Alta desde Administrador o Vendedor, selección del vehículo y del mecánico activo, prioridad, kilometraje de ingreso, seguimiento del estado, liquidación y cancelación. |
| Operación del mecánico | Órdenes asignadas, cronómetro persistido en segundos, solicitudes de repuestos, checklist técnico, historial por placa y bandeja de tareas. |
| Inventario | Catálogo de repuestos y accesorios, consulta de existencias, alertas de stock y registro de movimientos. La API permite creación, edición, entradas y salidas; la ampliación de la interfaz administrativa de escritura y carga de imágenes se sigue mediante el PR #88. |
| Proveedores | Directorio, relación pieza-proveedor, pedidos de abastecimiento y reasignación ante incumplimientos. |
| Garantías | Certificado asociado a la orden, cobertura temporal y por kilometraje, controles técnicos de entrega y gestión de reclamos. |
| Ventas y caja | Ventas de mostrador, pagos, cobro de órdenes de trabajo, ingresos, egresos y arqueo de caja. |
| BI y auditoría | Consultas analíticas, indicadores operativos y financieros, trazabilidad de acciones y cambios de datos. La sustitución de indicadores simulados en Finanzas se sigue mediante el PR #87. |

### Flujo principal del taller

```mermaid
flowchart LR
    A[Cliente y motocicleta] --> B[Alta de orden]
    B --> C[Asignación de mecánico]
    C --> D[Diagnóstico y reparación]
    D --> E[Solicitud y aprobación de repuestos]
    E --> F[Finalización y liquidación]
    F --> G[Checklist y garantía]
    G --> H[Cobro y entrega]
```

La solicitud de repuestos es opcional según el servicio. La agenda de citas puede utilizarse antes del ingreso, sin que una cita sea requisito para crear una orden.

## 2. Roles y permisos

Los permisos efectivos se aplican en Spring Security y en las reglas de negocio del backend. Los controles del frontend complementan, pero no sustituyen, la autorización del servidor.

| Rol | Alcance |
| --- | --- |
| `ADMINISTRADOR` | Gestión de clientes, usuarios y credenciales, trabajadores, órdenes, inventario, proveedores, tareas, caja y auditoría. Puede crear órdenes, asignar mecánicos, aprobar o rechazar repuestos y efectuar operaciones administrativas autorizadas. |
| `VENDEDOR` | Gestión de clientes y motocicletas, agenda de citas, consulta de catálogo, ventas de mostrador y alta de órdenes de servicio. No tiene acceso al listado general ni al detalle administrativo de órdenes. |
| `MECANICO` | Consulta y gestión técnica de sus órdenes asignadas, cronómetro, solicitudes de repuestos, checklist, tareas e historial autorizado. No crea órdenes ni accede a sus costos administrativos. La API permite iniciar atención y completar citas conforme a las transiciones válidas. |
| `GERENTE` | Perfil de solo lectura para supervisión de órdenes, inventario, proveedores, trabajadores, finanzas, BI y auditoría. No debe realizar operaciones de escritura. |

Rutas principales: `/admin`, `/vendedor`, `/mecanico`, `/gerente`. El router redirige a la vista del rol cuando se intenta acceder a una ruta no autorizada; el backend verifica nuevamente los permisos en cada operación protegida.

## 3. Arquitectura y tecnologías

```mermaid
flowchart LR
    U[Usuario en navegador] --> F[Frontend Vue / Vercel]
    F -->|HTTPS + JSON + JWT| B[API REST Java / Render]
    B -->|JDBC + SSL| D[(PostgreSQL / Neon)]
```

| Capa | Tecnología verificada en el repositorio | Infraestructura |
| --- | --- | --- |
| Frontend SPA | Vue 3.5, Vue Router 4, Vite 8, Axios, Chart.js y Lucide | Vercel |
| Backend REST | Java 21, Spring Boot **4.1.2**, Spring MVC, Spring Security, Spring Data JPA, Bean Validation y Maven | Render mediante Docker |
| Persistencia | PostgreSQL 17, JDBC, SQL, PL/pgSQL, restricciones, funciones, triggers y vistas analíticas | Neon |
| Seguridad | JWT firmado, BCrypt, RBAC, CORS y conexiones SSL hacia PostgreSQL | API y base de datos |
| Imágenes | Campo `imagenUrl` soportado en el backend y la base de datos; integración de subida a Cloudinary propuesta en #88 | Cloudinary, sujeto a configuración y fusión |

Las versiones de dependencias tienen como fuente de verdad [pom.xml](soulmotors-api/pom.xml) y [package.json](soul-motors-web/package.json). La versión funcional del MVP no implica que los paquetes tengan ese mismo número de versión.

## 4. Estructura del repositorio

```text
Soul-Motors/
├── Docs/                            # Documentación del proyecto y modelos
├── soulmotors-api/                  # Backend Java / Spring Boot
│   ├── database/scripts/
│   │   └── schema_and_seed.sql      # DDL, reglas SQL, vistas y datos de prueba
│   ├── src/main/java/com/soulmotors/api/
│   ├── src/main/resources/
│   │   └── application.properties
│   ├── src/test/                    # Pruebas unitarias y de integración
│   ├── .env.example
│   ├── Dockerfile
│   ├── mvnw / mvnw.cmd
│   └── pom.xml
├── soul-motors-web/                 # Frontend Vue / Vite
│   ├── src/
│   │   ├── components/
│   │   ├── config/
│   │   ├── router/
│   │   ├── services/
│   │   ├── utils/
│   │   └── views/
│   ├── package.json
│   ├── vite.config.js
│   └── vercel.json
└── README.md
```

La carpeta real del frontend es **`soul-motors-web`**, aunque el nombre interno del paquete npm conserva `vue-project`.

## 5. Base de datos

El esquema se administra con [schema_and_seed.sql](soulmotors-api/database/scripts/schema_and_seed.sql). Hibernate utiliza `spring.jpa.hibernate.ddl-auto=validate`: comprueba la compatibilidad del esquema, pero no crea ni migra las tablas.

### 5.1 Entidades (19 tablas)

| Dominio | Tablas |
| --- | --- |
| Seguridad y auditoría | `usuario`, `registro_auditoria` |
| Clientes y motocicletas | `cliente`, `vehiculo` |
| Agenda | `cita` |
| Inventario y abastecimiento | `pieza`, `proveedor`, `pieza_proveedor`, `movimiento_inventario`, `pedido_proveedor`, `detalle_pedido_proveedor` |
| Taller y garantías | `orden_trabajo`, `detalle_orden`, `garantia_orden`, `tarea` |
| Comercial y finanzas | `venta_mostrador`, `detalle_venta`, `pago`, `mov_caja` |

### 5.2 Integridad y cambios incorporados

- Relación cliente-vehículo 1:N y placa única; unicidad de correo de usuario sin distinción de mayúsculas y minúsculas.
- Tabla `cita` con referencias a cliente y vehículo, estado, fecha, hora, observaciones y un índice único parcial para impedir citas activas duplicadas por placa, fecha y hora.
- `orden_trabajo.tiempo_trabajado_seg` para acumulación precisa del cronómetro; se mantiene la compatibilidad con los minutos trabajados.
- `pieza.imagen_url` para almacenar la URL de la imagen, sin guardar archivos binarios en PostgreSQL.
- Bloqueos transaccionales para operaciones críticas de inventario, cobros y tareas concurrentes.
- Descuento de stock al aprobar piezas y reversión de piezas aprobadas al cancelar órdenes, según reglas del sistema.
- Arco exclusivo de pagos (orden o venta), control de duplicados de caja y validación de stock no negativo.
- Auditoría de operaciones críticas con actor autenticado, datos de cambio en JSONB y triggers SQL.

Funciones relevantes: `fn_aprobar_pieza_orden`, `fn_reverso_cancelacion_ot`, `fn_reasignar_pedido_proveedor`, `fn_obtener_empleado_menor_carga`, `fn_validar_vigencia_garantia` y `fn_audit_log_generico`.

### 5.3 Inteligencia de negocios

El script define nueve vistas analíticas:

- `vw_bi_ingresos_pnl`, `vw_bi_ventas_vendedor`, `vw_bi_rotacion_ritmo_piezas`
- `vw_bi_top_piezas`, `vw_bi_tasa_garantias`, `vw_bi_cumplimiento_proveedores`
- `vw_bi_arqueo_caja`, `vw_bi_conteo_estados`, `vw_bi_alertas_stock`

La disponibilidad de filtros y periodos en la interfaz depende de cada módulo y de su integración con la API. No se garantiza que todos los rangos analíticos estén habilitados en todas las pantallas.

## 6. Configuración del entorno

No guardar contraseñas, tokens, secretos JWT ni credenciales de infraestructura en Git. Utilizar archivos locales ignorados por Git o las variables de entorno del proveedor de despliegue.

### Backend

Copiar [`.env.example`](soulmotors-api/.env.example) a `.env` dentro de `soulmotors-api` y completar los valores de la instancia correspondiente.

| Variable | Uso |
| --- | --- |
| `DB_URL` | URL JDBC de PostgreSQL, p. ej. `jdbc:postgresql://<host>/neondb?sslmode=require` para Neon. |
| `DB_USER`, `DB_PASSWORD` | Credenciales de la base de datos. |
| `JWT_SECRET` | Secreto de firma de al menos 32 caracteres. |
| `CORS_ORIGINS` | Orígenes permitidos, separados por comas, sin barra final. |
| `JWT_EXPIRATION_MINUTES` | Opcional; 480 minutos por defecto. |
| `PORT` | Opcional; 8080 por defecto. Render puede inyectarlo. |
| `DB_POOL_SIZE` | Opcional; 5 conexiones por defecto. |
| `KEEPALIVE_ENABLED`, `KEEPALIVE_URL` | Configuración opcional del auto-ping; la URL puede provenir de `RENDER_EXTERNAL_URL`. |

Fuente: [application.properties](soulmotors-api/src/main/resources/application.properties).

### Frontend

Crear `soul-motors-web/.env.local` para desarrollo o configurar la variable correspondiente en Vercel:

```dotenv
VITE_API_BASE_URL=http://localhost:8080/api
```

El cliente Axios prioriza `VITE_API_BASE_URL`, admite `VITE_API_URL` como alternativa y utiliza `http://localhost:8080/api` por defecto. Para despliegue, indicar la URL HTTPS de Render terminada en `/api`.

Las variables con prefijo `VITE_` son públicas en el navegador: **nunca deben contener secretos**. Para la integración de imágenes, consultar [PR #88](https://github.com/SoulMotors/Soul-Motors/pull/88) y el archivo de configuración que se incorpore con su fusión.

## 7. Instalación local

Requisitos: Git, JDK 21, Node.js compatible con el campo `engines` del frontend (`^22.18.0 || >=24.12.0`), npm y acceso a una base PostgreSQL 17 de desarrollo.

```bash
git clone https://github.com/SoulMotors/Soul-Motors.git
cd Soul-Motors
git switch develop
```

### 7.1 Base de datos

1. Crear una base vacía de desarrollo en PostgreSQL o una rama aislada de Neon.
2. Ejecutar `soulmotors-api/database/scripts/schema_and_seed.sql` sobre esa base.
3. Configurar la conexión y las variables del backend.

**Importante:** el script contiene sentencias DDL de creación sin `IF NOT EXISTS` para tablas iniciales. No debe ejecutarse íntegramente sobre una base existente. En actualizaciones, aplicar únicamente las modificaciones necesarias mediante un procedimiento revisado, con respaldo previo.

### 7.2 Backend

Desde una terminal, después de configurar `.env`:

```bash
cd soulmotors-api
./mvnw spring-boot:run
```

En Windows: `.\mvnw.cmd spring-boot:run`.

Comprobar `GET http://localhost:8080/api/health`.

### 7.3 Frontend

Desde otra terminal, situada en la raíz del repositorio:

```bash
cd soul-motors-web
npm install
npm run dev
```

Abrir `http://localhost:5173` (o el puerto indicado por Vite). Para una compilación de distribución, ejecutar `npm run build`; la salida se genera en `dist/`.

### 7.4 Usuarios de prueba

El esquema incluye datos semilla para ejercitar los cuatro roles. Utilizar las cuentas de prueba entregadas por el equipo o configurar usuarios de desarrollo en una instancia aislada. No se publican contraseñas en este documento. Rotar o deshabilitar todas las cuentas semilla antes de utilizar el sistema con información real.

## 8. Despliegue en la nube

El orden de instalación es **Neon → Render → Vercel → validación de CORS y pruebas**.

1. **Neon:** crear la base PostgreSQL 17, inicializar una instancia nueva o aplicar exclusivamente los cambios de esquema pendientes. Verificar las 19 tablas, vistas e integridad.
2. **Render:** conectar el repositorio, seleccionar la rama autorizada, usar `soulmotors-api` como Root Directory y Docker como runtime. Configurar las variables del backend y comprobar `/api/health` y los logs de arranque.
3. **Vercel:** configurar el proyecto con Root Directory `soul-motors-web`, preset Vite, comando `npm run build`, directorio de salida `dist` y URL base HTTPS de la API. [vercel.json](soul-motors-web/vercel.json) mantiene las rutas de la SPA al recargar.
4. **CORS y QA:** permitir el origen exacto de Vercel en Render. Verificar login, persistencia de datos y restricciones por rol, así como el commit desplegado en cada plataforma.

No se presupone que un merge implique un despliegue exitoso. Confirmar el estado en los paneles de infraestructura y revisar posibles arranques en frío del backend.

## 9. API y reglas de negocio

La API usa el prefijo `/api`, JSON y autenticación mediante `Authorization: Bearer <token>` en las operaciones protegidas. Los errores de negocio se comunican mediante estados HTTP y el formato común `ApiError` (incluido el campo `mensaje`).

### Endpoints representativos

| Método y ruta (relativa a /api) | Operación |
| --- | --- |
| `POST /auth/login`, `GET /auth/me` | Autenticación y perfil de sesión. |
| `GET /usuarios`, `PUT /usuarios/{id}/credenciales` | Administración de usuarios y credenciales. |
| `GET /motos`, `GET /clientes/{id}/motos`, `POST /clientes/{id}/motos` | Consulta y registro de motocicletas. |
| `GET /trabajadores/mecanicos-activos` | Consulta de mecánicos disponibles para asignación. |
| `GET /citas`, `POST /citas`, `PUT /citas/{id}`, `PATCH /citas/{id}/estado` | Agenda, modificación y transiciones autorizadas. |
| `POST /ordenes` | Creación de orden por Administrador o Vendedor. |
| `GET /ordenes/mis-ordenes`, `GET /ordenes/{id}` | Consulta de órdenes según permisos. |
| `PATCH /ordenes/{id}/cronometro`, `PATCH /ordenes/{id}/avanzar` | Registro de tiempo y avance operativo. |
| `GET /ordenes/{id}/detalles`, `POST /ordenes/{id}/detalles` | Consulta y solicitud de repuestos. |
| `POST /ordenes/{id}/pagos` | Cobro de una orden con validaciones de liquidación y garantía. |
| `GET /piezas`, `POST /piezas`, `PUT /piezas/{id}` | Catálogo y gestión administrativa de piezas. |
| `POST /piezas/{id}/entradas`, `POST /piezas/{id}/salidas` | Movimientos de stock autorizados. |
| `GET /bi/resumen`, `GET /caja/resumen-turno` | Resumen analítico y arqueo. |

Esta tabla es una referencia de integración, no un inventario exhaustivo de la API. Los controladores y DTO de Java son la fuente de verdad para rutas, permisos y cuerpos de petición.

### Reglas críticas

- **Órdenes:** estados `DIAGNOSTICO → PENDIENTE → EN_PROCESO → FINALIZADA → ENTREGADA`, con cancelación según permisos y validaciones. Solo Administrador y Vendedor crean órdenes; el mecánico opera las asignadas.
- **Cierre y cobro:** una orden no puede cerrarse incumpliendo las validaciones de piezas pendientes. El cobro y entrega requieren las validaciones de garantía y checklist aplicables, monto válido y ausencia de pago duplicado.
- **Citas:** estados `PROGRAMADA`, `CONFIRMADA`, `EN_ATENCION`, `COMPLETADA` y `CANCELADA`. Las dos últimas son finales; el backend valida las transiciones y normaliza la hora a minutos.
- **Inventario:** las categorías válidas son `Repuesto` y `Accesorio`. El DTO vigente usa `sku`, `nombre`, `categoria`, `sistema`, `imagenUrl`, `precioVenta`, `stockInicial`, `stockMinimo` y `stockMaximo`. Las entradas y salidas reciben `{ "cantidad": 1 }`; las salidas no pueden superar el stock existente.
- **Stock máximo:** al crear una pieza, omitir el máximo o enviar `null` aplica el valor 50; en una edición, `null` conserva el valor existente. La edición general no modifica el stock actual.
- **Gerencia:** mantener el perfil de solo lectura; las acciones de escritura se reservan a los roles autorizados.

## 10. Pruebas y estado de integración

### Verificación técnica

```bash
# Backend (desde soulmotors-api)
./mvnw clean test

# Frontend (desde soul-motors-web)
npm run build
```

En Windows utilizar `.\mvnw.cmd clean test`. El PR [#89](https://github.com/SoulMotors/Soul-Motors/pull/89) reportó **185/185 pruebas de backend satisfactorias**, incluyendo integración con PostgreSQL 17 y validación del esquema. Este resultado corresponde a ese PR; repetir las pruebas sobre el commit de entrega.

### Cierre de integración

Cambios incorporados en `develop`: agenda de citas (#65, #66, #71), cronómetro en segundos (#70, #89), permisos y alta de órdenes (#76, #84), mapeo de órdenes (#81), navegación de tareas (#75) y correcciones transaccionales, de garantía y stock (#86, #89).

Al momento de esta actualización, las siguientes mejoras se encuentran en PR abiertos. Su estado actual se puede consultar en los enlaces:

| PR | Alcance |
| --- | --- |
| [#85](https://github.com/SoulMotors/Soul-Motors/pull/85) | Actualización de detalles y estado de órdenes en liquidación. |
| [#87](https://github.com/SoulMotors/Soul-Motors/pull/87) | Indicadores reales de Finanzas y resumen de turno. |
| [#88](https://github.com/SoulMotors/Soul-Motors/pull/88) | Escritura de inventario desde la interfaz y carga de imágenes. |

No se presentan como funcionalidades completamente integradas hasta su fusión y verificación funcional. Consultar [PR abiertos](https://github.com/SoulMotors/Soul-Motors/pulls) para el estado vivo.

### Checklist UAT de entrega

- Autenticación, redirección y restricciones de los cuatro roles; comprobar tema claro y oscuro.
- Alta de clientes y vehículos, búsqueda por placa y creación de citas con y sin vehículo registrado.
- Crear una orden desde Administrador y Vendedor; verificar asignación, cronómetro, solicitud de piezas, garantía, cobro y entrega.
- Revisar persistencia de stock, movimientos, ventas de mostrador, caja y auditoría; contrastar indicadores con la API.
- Recargar la aplicación después de cambios y confirmar persistencia real. Probar respuestas de error, permisos denegados y operaciones duplicadas.
- Verificar los despliegues de Vercel y Render y registrar el resultado de las pruebas contra el commit final.

## 11. Flujo de trabajo y equipo

- `main`: rama estable de referencia.
- `develop`: rama de integración del proyecto.
- Ramas de trabajo: `feat/<alcance>-<descripcion>`, `fix/<alcance>-<descripcion>` y `docs/<descripcion>`.
- Integrar cambios funcionales mediante PR revisados, comprobar conflictos y respetar la secuencia de base de datos, backend y frontend.
- No añadir funcionalidades durante el cierre de QA sin aprobación del Product Owner.

| Integrante | Rol | Responsabilidades |
| --- | --- | --- |
| **Josué** | Product Owner | Alcance, priorización, revisión de PR y aceptación funcional. |
| **Yohely** | Scrum Master / Project Manager | Seguimiento del sprint, coordinación y gestión de impedimentos. |
| **Luisa** | Backend 1 | Autenticación, usuarios, clientes, vehículos, órdenes, garantías, tareas, citas y despliegue de API. |
| **Neyer** | Backend 2 | Inventario, proveedores, pedidos, ventas, pagos, caja y BI. |
| **Leider** | Base de datos | Modelo relacional, integridad, funciones, triggers, vistas analíticas y Neon. |
| **Jhon** | Frontend | Interfaz de escritorio, temas, vistas por rol, integración REST y correcciones de QA. |

La documentación académica de referencia se conserva en el directorio `Docs/`. Ante divergencias entre la especificación inicial y la implementación, consultar los contratos y el código de la rama correspondiente.
