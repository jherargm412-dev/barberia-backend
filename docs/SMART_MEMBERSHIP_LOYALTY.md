# House of Cut — CU32 y CU33


## Identificación de casos de uso

| Código | Nombre formal | Nombre comercial |
|---|---|---|
| CU32 | Gestionar membresías y créditos | Smart Membership |
| CU33 | Gestionar fidelización personalizada con IA | Smart Loyalty AI |

CU29 ya se utiliza para pagos con tarjeta. En la rama remota dev-eduardo, CU30 se usa para recordatorios de recorte y CU31 para calificaciones de barberos; por eso nuestros módulos se identifican como CU32 y CU33. CU32 y CU33 identifican los módulos nuevos; los números de migraciones Flyway son independientes de los números de casos de uso. La migración V35 conserva su nombre.

## Alcance y arquitectura auditada

Rama de ambos repositorios: `feature/smart-membership-loyalty`. El frontend se desarrolla en el worktree `C:/Users/HP/Desktop/PROYECTOS/barberia-backend/.worktrees/frontend`; sigue siendo parte del repositorio **barberia-frontend**, no del backend. No se ha hecho merge a main ni despliegue de estos módulos.

Backend: Java 21, Spring Boot, Spring Security con JWT y permisos calculados desde la BD por petición, JPA, PostgreSQL y migraciones Flyway. Frontend: React, TypeScript, React Router, MUI y cliente Axios compartido con interceptor de autenticación. Se conservan rutas, seguridad y componentes anteriores.

Entidades reutilizadas: `Cliente`, `Usuario`, `Servicio`, `Reserva`, `Caja`, `MovimientoCaja`, `PagoAnticipo`, `NotaVenta`. El módulo nuevo usa `JdbcTemplate` sobre la misma conexión y las transacciones Spring, para consultar agregados y bloquear filas explícitamente. Las tablas nuevas son entidades relacionales; **no se añadieron clases JPA ni repositorios JPA nuevos**. Los DTO de entrada son records validados; las consultas devuelven proyecciones de datos reales.

Infraestructura previamente revisada: frontend y API en Render, PostgreSQL en Neon. El antiguo PostgreSQL gratuito de Render estaba suspendido; la aplicación se reconectó a Neon. Esta implementación todavía necesita su propia validación y despliegue: que el sitio anterior funcione no prueba los casos de uso nuevos.

## Reglas del MVP

1. Un administrador o recepcionista configura planes de uno o tres meses, precio por ciclo, créditos, acumulación máxima y costo por servicio. No se crean planes ni movimientos comerciales de ejemplo al migrar.
2. Un cliente solicita su plan, o recepción registra la solicitud para un cliente existente. Solo puede existir un contrato pendiente/activo por cliente, incluyendo el que está vencido y espera renovación.
3. La adquisición queda **PENDIENTE**. Recepción confirma que recibió efectivo o QR y elige una caja abierta. La activación registra un ingreso real en `movimiento_caja`, su referencia en `pago_membresia` y la acreditación en el monedero, en una sola transacción. No se verifica un banco QR ni se simula una pasarela.
4. El canje cubre **el servicio completo de una reserva existente**, pendiente, del mismo cliente y dentro de la vigencia. No admite reservas con anticipo o venta ya registrados. Descuenta el costo del servicio, registra CANJE y confirma la reserva sin inventar dinero recibido. Reprogramar tampoco permite superar el vencimiento del contrato que cubre la cita.
5. La cancelación de la reserva por el flujo existente devuelve créditos una sola vez si la membresía sigue activa y vigente. Si venció o se canceló la membresía, no se devuelve saldo utilizable. Una inasistencia consume el canje.
6. La vigencia se calcula por meses de calendario: inicio inclusivo y vencimiento = inicio + meses − 1 día. Se usa la fecha de Bolivia para decisiones del módulo. VENCIDA es una proyección del estado ACTIVA y su fecha, no un proceso que borra historial.
7. Renovación **después del vencimiento**, con cobro completo y nuevo ciclo desde hoy. Conserva `min(saldo anterior, límite de acumulación)`; registra VENCIMIENTO por lo que no se acumula y RENOVACION por los créditos nuevos. El saldo vencido no se puede gastar antes de renovar. No hay débito bancario ni renovación automática.
8. Cancelar membresía cierra el saldo y registra CANCELACION; no genera reembolso monetario. Los contratos preservan sus condiciones: un plan con contratos no se reescribe. Puede retirarse de nuevas adquisiciones sin afectar contratos vigentes y crearse otro plan.
9. Los indicadores se calculan con contratos y pagos reales. MRR = suma de precio / meses de contratos vigentes: es ingreso recurrente normalizado, no dinero efectivamente cobrado. Ingreso del mes = pagos de membresía registrados ese mes. Renovaciones = cobros RENOVACION de 30 días. Tasa de cancelación = contratos pagados cancelados en 30 días / contratos pagados cuya vigencia alcanzó los últimos 30 días. Es una definición operativa explícita, no una predicción.
10. El perfil de fidelización utiliza reservas ATENDIDAS para visitas, última atención, frecuencia y preferencias. Sin historia no se inventan preferencias. Inactividad: más de 45 días sin atención. La recomendación de membresía es una regla trazable: cobertura del servicio preferido, capacidad para la frecuencia de los últimos 90 días y menor costo mensual primero. No se etiqueta esa regla como IA.
11. El cliente autoriza o revoca WhatsApp desde **su propia cuenta**. Recepción no puede otorgarse consentimiento por él. Generación y enlace requieren autorización. El resultado comercial se informa manualmente: BORRADOR, CONTACTADO, RESPONDIO, CONVERTIDO o DESCARTADO. Abrir WhatsApp no se registra automáticamente como envío ni conversión.
12. IA real opcional mediante OpenAI Chat Completions. Requiere clave y modelo en el backend. Se envían métricas agregadas sin nombre, teléfono ni identidad del cliente. Un fallo devuelve un error; no se sustituye silenciosamente por una plantilla. La alternativa explícita se guarda con origen PLANTILLA. El borrador requiere revisión humana antes del envío manual.

## Rutas de pantalla

| Ruta | Pantalla | Acceso |
|---|---|---|
| `/membresias` | Planes, adquisición, activación/renovación en caja, contratos, monedero, canje, historial y consentimiento propio | MEMBRESIA_USAR o MEMBRESIA_GESTIONAR |
| `/fidelizacion` | Segmentos, perfil, preferencias, recomendaciones, vencimientos, borradores y seguimiento | FIDELIZACION_GESTIONAR |

La navegación nueva aparece en **House of Cut Club**. Después de aplicar V35, recargar la página o iniciar sesión otra vez para actualizar el menú de permisos. Los permisos de API se comprueban de nuevo en el servidor; ocultar una opción no es la protección de seguridad.

## Mapa de archivos y métodos

Raíz backend: `C:/Users/HP/Desktop/PROYECTOS/barberia-backend/`.

| Archivo relativo a la raíz backend | Responsabilidad y métodos principales |
|---|---|
| `src/main/java/com/example/backend/modulos/fidelizacion/controller/SmartController.java` | Endpoints REST y `@PreAuthorize`; portal, crear, editar, disponibilidad, solicitar, activar, renovar, cancelar, canjear, movimientos, consentimiento, dashboard, perfil, mensaje, resultado |
| `src/main/java/com/example/backend/modulos/fidelizacion/service/MembresiaService.java` | Planes y transacciones: guardarPlan, disponibilidadPlan, solicitar, cobrar, canjear, cancelar, movimientos, portal; comprobarCliente y clientePropio protegen propiedad; guardarContacto vuelve a comprobar consentimiento al guardar |
| `src/main/java/com/example/backend/modulos/fidelizacion/service/LoyaltyService.java` | clientes, perfil, consentimientoPropio, consentido, generar, dashboard, resultado, iaDisponible; análisis real y llamada al proveedor |
| `src/main/resources/db/migration/V35__smart_membership_loyalty.sql` | Tablas, FK, restricciones, índices, permisos y triggers; smart_cancelacion, smart_evitar_doble_cobro |
| `src/main/java/com/example/backend/modulos/servicios_reservas/entity/Reserva.java` | Campo de lectura cubiertaMembresia mediante Formula; conserva anticipoPagado con su significado monetario original |
| `src/main/java/com/example/backend/modulos/servicios_reservas/repository/ReservaRepository.java` | finCoberturaMembresia consulta el vencimiento del contrato que cubrió la cita |
| `src/main/java/com/example/backend/modulos/servicios_reservas/service/gestionar_citas/ReservaService.java` | reprogramar impide mover una cita cubierta fuera de la vigencia de su membresía |
| `src/main/java/com/example/backend/modulos/servicios_reservas/dto/gestionar_citas/ReservaResponse.java` | Añade cubiertaMembresia a la respuesta de cita |
| `src/main/java/com/example/backend/modulos/servicios_reservas/mapper/gestionar_citas/ReservaMapper.java` | aResponse incluye la cobertura por créditos |
| `src/main/java/com/example/backend/modulos/servicios_reservas/service/solicitar_cita/ReservaInvitadoService.java` | publica conserva la cobertura sin revelar identidad completa |
| `src/main/java/com/example/backend/modulos/servicios_reservas/service/registrar_pago_anticipo/PagoAnticipoService.java` | reservaPorCobrar rechaza anticipo de cita cubierta; también protege el inicio del pago web que reutiliza esa validación |
| `src/main/java/com/example/backend/modulos/ventas_caja/service/registrar_venta/VentaService.java` | validarCitaDisponible rechaza cobrar nuevamente la reserva cubierta |
| `src/main/resources/application.properties` y `.env.example` | Configuración exclusiva del servidor para IA |
| `src/test/java/com/example/backend/modulos/fidelizacion/SmartControllerIT.java` | Integración con PostgreSQL, transacciones con rollback: activación, cobro, canje repetido, devolución, renovación, insuficiencia, reserva ajena, consentimiento, ausencia de historia y validación |
| `src/test/java/com/example/backend/modulos/fidelizacion/SmartRulesTest.java` | Reglas de consentimiento, origen de plantilla, ausencia de IA, propiedad, períodos y resultados válidos |
| `src/test/java/com/example/backend/modulos/seguridad_usuarios/AuthControllerIT.java` y `RolControllerIT.java` | Expectativas explícitas del catálogo ampliado: 40 permisos totales, 38 de administrador y 23 de recepción; comprueban también los códigos Smart |

Raíz frontend: `C:/Users/HP/Desktop/PROYECTOS/barberia-backend/.worktrees/frontend/`.

| Archivo relativo a la raíz frontend | Responsabilidad |
|---|---|
| `src/modulos/fidelizacion/SmartPages.tsx` | MembershipPage, LoyaltyPage, Hero, Metric; tipos de proyección, estados de carga/error/vacío y operaciones sobre API real |
| `src/modulos/fidelizacion/smart.css` | Identidad negro/dorado, monederos, planes, paneles, tablas, perfiles, adaptación móvil y foco de teclado |
| `src/app/AppRouter.tsx` | Rutas protegidas de ambos módulos |
| `src/shared/layouts/MainLayout.tsx` | Menú del Club filtrado por permisos |
| `src/modulos/servicios_reservas/types/gestionar_citas.ts` | Propiedad adicional cubiertaMembresia |
| `src/modulos/servicios_reservas/pages/solicitar_cita/MisCitasPage.tsx` | Explica la cobertura por créditos al cliente |
| `src/modulos/servicios_reservas/components/gestionar_citas/CitasLista.tsx` | Identifica la cobertura y oculta el cobro de venta de esa reserva |

## Endpoints

Todos tienen prefijo `/api/v1/smart`; requieren JWT válido.

| Método y ruta | Método controlador → servicio | Permiso |
|---|---|---|
| GET `/membresias` | portal → portal | MEMBRESIA_GESTIONAR / MEMBRESIA_USAR |
| POST `/planes` | crear → guardarPlan | MEMBRESIA_GESTIONAR |
| PUT `/planes/{id}` | editar → guardarPlan | MEMBRESIA_GESTIONAR |
| PATCH `/planes/{id}` | disponibilidad → disponibilidadPlan | MEMBRESIA_GESTIONAR |
| POST `/membresias` | solicitar → solicitar | MEMBRESIA_GESTIONAR / MEMBRESIA_USAR |
| POST `/membresias/{id}/activar` | activar → cobrar(renovar=false) | MEMBRESIA_GESTIONAR |
| POST `/membresias/{id}/renovar` | renovar → cobrar(renovar=true) | MEMBRESIA_GESTIONAR |
| POST `/membresias/{id}/cancelar` | cancelar → cancelar | MEMBRESIA_GESTIONAR / MEMBRESIA_USAR + propiedad |
| POST `/membresias/{id}/canjear/{reserva}` | canjear → canjear | MEMBRESIA_GESTIONAR / MEMBRESIA_USAR + propiedad |
| GET `/membresias/{id}/movimientos` | movimientos → movimientos | MEMBRESIA_GESTIONAR / MEMBRESIA_USAR + propiedad |
| PUT `/consentimiento` | consentimiento → consentimientoPropio | MEMBRESIA_USAR + cliente propio |
| GET `/loyalty` | dashboard → dashboard | FIDELIZACION_GESTIONAR |
| GET `/loyalty/clientes/{id}` | perfil → perfil | FIDELIZACION_GESTIONAR |
| POST `/loyalty/clientes/{id}/mensaje?ia=true` | mensaje → generar | FIDELIZACION_GESTIONAR + consentimiento |
| POST `/loyalty/clientes/{id}/mensaje?ia=false` | mensaje → generar, origen PLANTILLA | FIDELIZACION_GESTIONAR + consentimiento |
| PATCH `/loyalty/contactos/{id}` | resultado → resultado | FIDELIZACION_GESTIONAR |

Cuerpos principales:

```json
{"nombre":"Nombre elegido por recepción","meses":1,"precio":80,"creditos":4,"acumulacion":1,"activo":true,"servicios":{"ID_REAL_SERVICIO":2}}
```

El precio anterior es solo un **ejemplo de estructura de petición**, no un plan sembrado ni una tarifa recomendada. La clave del objeto servicios debe ser un ID numérico existente del catálogo.

```json
{"planId":1,"clienteId":1}
```

El cliente puede omitir clienteId: el servidor resuelve su identidad desde el JWT. Recepción selecciona el cliente real.

```json
{"cajaId":1,"medio":"EFECTIVO"}
```

Activar y renovar registran un pago recibido. Medio alternativo: QR.

```json
{"aceptar":true}
```

Consentimiento propio; false revoca.

```json
{"resultado":"RESPONDIO"}
```

## Tablas y relaciones

| Tabla nueva | Claves y datos |
|---|---|
| plan_membresia | id; nombre, meses, precio, creditos, acumulacion, activo |
| plan_servicio | PK(plan_id,servicio_id); FK plan_membresia y servicio; costo de canje |
| membresia | id; FK cliente y plan; estado, inicio, vencimiento, saldo, precio y meses contratados, creada, cancelada |
| movimiento_credito | id; FK membresia, reserva opcional y usuario opcional; tipo, cantidad con signo, fecha; UNIQUE(reserva_id,tipo) |
| pago_membresia | id; FK membresia y movimiento_caja único; tipo, monto, fecha |
| consentimiento_fidelizacion | PK/FK cliente; whatsapp, fecha, FK usuario que otorga/revoca |
| contacto_fidelizacion | id; FK cliente y usuario; mensaje, origen, resultado, fecha |

No se duplican clientes, servicios, usuarios, reservas ni cajas. El trigger de cancelación se ejecuta cuando el módulo anterior cambia el estado de una reserva. Los triggers de pago y venta añaden protección contra doble cobro, además de las validaciones Java. Canje y cancelación bloquean reserva antes que membresía; los cobros bloquean caja antes que membresía. Una operación fallida revierte saldo, asiento y dinero conjuntamente.

## Configuración y puesta en marcha

Antes de desplegar, realizar copia de seguridad y validar V35 en una base de prueba. Spring/Flyway aplica la migración al iniciar el backend actualizado. Desplegar después el frontend de la misma rama. No ejecutar migraciones manuales además de Flyway ni volver a main sin considerar la compatibilidad del esquema.

Variables nuevas, solo backend:

```dotenv
LOYALTY_AI_KEY=
LOYALTY_AI_MODEL=
```

Usar una clave real y un identificador de modelo habilitado en la cuenta del proveedor. Sin ambos, el resto del módulo sigue funcionando y el botón de IA se deshabilita con una explicación. No poner la clave en variables VITE ni en Git. La API de IA tiene facturación independiente de ChatGPT.

Comandos normales del proyecto, desde cada repositorio:

```powershell
# Backend: PostgreSQL LOCAL accesible; aplicación-test usa solo el esquema cu_test.
.\gradlew.bat test
.\gradlew.bat bootRun

# Frontend, desde el worktree.
npm ci
npm run build
npm run dev
```

Los tests de integración existentes limpian el esquema cu_test con Flyway: nunca apuntar TEST_DB_URL a Neon ni a una base de producción. Los ensayos de este trabajo fijaron la URL de pruebas explícitamente al localhost; las credenciales locales rechazadas bloquearon la primera ejecución. Ver estado de validación al final.

## Guion de defensa

1. Mostrar AppRouter y MainLayout: ruta protegida y permiso.
2. En MembershipPage configurar un plan con servicios existentes; explicar período, costo en créditos y acumulación.
3. Solicitar membresía para un cliente real: queda pendiente. Abrir caja y registrar pago recibido para activarla. Mostrar `cobrar`, `pago_membresia` y el ingreso en caja.
4. Crear una reserva en el caso de uso existente. Desde el monedero canjearla. Mostrar `canjear`: propiedad, vigencia, servicio incluido, saldo, bloqueo, movimiento y confirmación, todo transaccional.
5. Mostrar la cita cubierta en MisCitas/CitasLista. Explicar que no hay anticipo ficticio. Cancelar la reserva y mostrar la devolución en historial y el trigger smart_cancelacion.
6. Abrir LoyaltyPage. Mostrar visitas atendidas, preferencias, criterio de inactividad y planes compatibles. Si no hay atenciones reales, mostrar el estado sin historial; no presentar registros inventados como resultados reales.
7. Con una cuenta cliente autorizar WhatsApp. Volver a recepción y generar un borrador. Mostrar origen IA solo si existe una llamada real exitosa; en otro caso usar y explicar PLANTILLA.
8. Revisar el texto, abrir WhatsApp manualmente y registrar el resultado real. Explicar las métricas del dashboard y la diferencia entre una conversión informada y una medición automática.

## Límites que deben declararse

- MVP sin suscripción bancaria automática, reembolsos monetarios, renovación anticipada ni pago parcial con créditos más efectivo.
- Una membresía cubre servicios del catálogo, no productos, propinas ni combinaciones de varios servicios en una misma reserva.
- No se crearon liquidaciones de comisión de barbero para atenciones cubiertas con créditos. El módulo anterior calcula comisiones desde detalles de venta; este MVP impide generar una venta duplicada para cobrar una reserva cubierta. Esa política contable requiere una ampliación específica antes de usarlo comercialmente con comisionistas.
- WhatsApp abre una conversación; no integra WhatsApp Business API ni demuestra entrega o lectura. Los resultados son manuales y se identifican como tales.
- No hay datos históricos restaurados del PostgreSQL antiguo en estos cambios. La calidad de análisis depende de las atenciones existentes en la base elegida.
- Los listados se limitan a 1.000 clientes, 200 reservas pendientes y los últimos 100 registros de historial / 50 contactos por perfil. Hace falta paginación para mayor escala.
- No se ejecutan cobros ni envíos externos durante pruebas. La IA no se puede certificar de punta a punta sin credenciales válidas y una generación real. Las pantallas no se validaron mediante una sesión manual completa en navegador en esta entrega.

## Estado de validación

Validación final: **300 pruebas ejecutadas, 0 fallos y 0 errores**, distribuidas en 41 clases/suites. Incluye 8 pruebas SmartControllerIT y 6 SmartRulesTest. La suite completa validó también los módulos existentes. Las cuatro expectativas antiguas de permisos se actualizaron a los códigos y cantidades de V35, conservando las comprobaciones de autorización.

| Verificación | Resultado |
|---|---|
| Compilación Java 21 y compilación de pruebas | Correctas |
| Migración Flyway hasta V35, PostgreSQL 17 temporal | Correcta |
| Suite completa Gradle/JUnit | 300 pruebas, todas aprobadas |
| TypeScript del frontend | Sin errores |
| ESLint de los 6 archivos TypeScript/TSX modificados | Sin errores ni advertencias |
| Build Vite de producción | Correcto; persiste el aviso de paquetes grandes, incluido Vosk del módulo anterior |
| git diff --check en ambos repositorios | Sin errores de espacios |
| Generación real con proveedor IA | Pendiente de credenciales y modelo válidos |
| Navegación manual completa en navegador | No ejecutada |
| Merge / publicación | Código inicial publicado en dev-lucas; integración y despliegue pendientes. Ver REVISION_MERGE_Y_PENDIENTES_CU32_CU33.md |

Se utilizó un clúster temporal en `.gradle/smart-pg`, puerto local 55432, usuario exclusivo de prueba, contraseña aleatoria fuera de Git y esquema cu_test. PostgreSQL se inició y detuvo en la misma ejecución de la suite; quedó detenido al finalizar. No se cambió la contraseña de PostgreSQL habitual ni se utilizó Neon para probar. El primer intento contra el PostgreSQL habitual falló por autenticación y no se contó como validación de comportamiento.

Por las restricciones de escritura de las cachés globales se usó una caché Gradle dentro de .gradle y se reutilizaron en lectura las dependencias ya instaladas del frontend original. La comprobación TypeScript y el build emplearon configuraciones temporales para resolver esas mismas dependencias desde el worktree. No se logró completar npm ci offline por falta de paquetes en caché; no se modificaron package.json ni package-lock.json. Para una instalación nueva, ejecutar npm ci con acceso al registro y luego los comandos normales del proyecto.

Informe HTML de la última suite: `C:/Users/HP/Desktop/PROYECTOS/barberia-backend/build/reports/tests/test/index.html`. Resultados JUnit: `build/test-results/test/`. Evidencia de la ejecución: `.gradle/smart-full-test-output.log` (archivos generados, fuera de Git).

## Integración de migraciones con dev-eduardo

Comprobación de solo lectura en Neon, proyecto houseofcut-repechaje, rama production, base barber: sin filas para versiones 34/35; última versión exitosa 33 (32 migraciones). No se modificó la base.

Nuestra migración se renombró a `V35__smart_membership_loyalty.sql` sin cambiar sus bytes SQL. Eduardo conserva `V34__cu31_calificaciones.sql`. El cambio elimina la duplicidad de versiones al integrar ambas ramas; los conflictos de código identificados en el reporte siguen pendientes.

Si otro entorno ya había aplicado la antigua V34 de membresías, revisar su historial antes de actualizarlo. Las pruebas temporales se recrean con Flyway; no se borró ni reparó ningún historial de producción.


### Validación del cambio V35

- Neon, rama production y base barber: consulta de solo lectura sin versiones 34/35; última versión exitosa 33. No se modificó el esquema ni el historial de Neon.
- El archivo pasó de V34__smart_membership_loyalty.sql a V35__smart_membership_loyalty.sql; su SQL permanece idéntico al commit anterior.
- Suite completa de nuestra rama con V35: 300 pruebas, cero fallos y errores. Evidencia: .gradle/v35-tests.log y .gradle/v35-suite-summary.json.
- Comprobación adicional con la V34 de calificaciones descargada de dev-eduardo, agregada solo a los recursos temporales de prueba: 8 pruebas SmartControllerIT aprobadas. El historial temporal confirmó 34/cu31 calificaciones y luego 35/smart membership loyalty, ambas exitosas. Esto valida la coexistencia de esas migraciones, no el merge completo del código de Eduardo.
- El último HTML de pruebas corresponde a esta comprobación adicional de 8 pruebas; el resultado de las 300 queda en el log y resumen indicados.

**Orden de integración y despliegue:** integrar la V34 de Eduardo antes de desplegar nuestra V35, o desplegar ambas juntas. No desplegar V35 sola y añadir V34 después sin revisar el historial, pues Flyway normalmente rechaza una migración pendiente con versión inferior a la ya aplicada. No se habilitó out-of-order ni se ejecutó repair. Los otros conflictos de código documentados siguen pendientes.
