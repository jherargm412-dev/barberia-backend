# Revisión de integración y pendientes — CU32 / CU33

## Estado y alcance

Código funcional inicial publicado en dev-lucas: backend `442968b35cb4438fbe4bc7bcd88a2c1e73bdb7b9`, frontend `439873835a12755aabc11e6735c9d5c73ddd0626`. Nombres locales corregidos: CU32 Gestionar membresías y créditos; CU33 Gestionar fidelización personalizada con IA. CU30/CU31 ya están usados en dev-eduardo.

La API de GitHub rechazó actualizar los nombres con HTTP 403 Resource not accessible by integration. El entorno también limita escrituras en .git. Se preparó `.gradle/publicar-cu32-cu33.ps1` para publicar solo documentación y etiquetas desde PowerShell del usuario, sin force, sin main, sin render.yaml y sin .env.

## Comparación con main

En las revisiones consultadas, dev-lucas está 5 commits detrás de main en backend y 6 en frontend. Se compararon las modificaciones de ambas ramas desde su ancestro común. Los 4 archivos modificados por ambos lados se sometieron a mezcla de tres vías con git merge-file, en archivos temporales y sin cambiar las ramas reales. Los cuatro combinan sin conflictos de texto. Los cambios de main incluyen reorganización de reportes, voz y pasarela bajo reportes_integraciones; deben conservarse al integrar.

Esto NO equivale a haber realizado ni probado un merge completo. Faltan compilar y ejecutar las pruebas sobre el árbol integrado, comprobar los renombrados de módulos y revisar el esquema del entorno de despliegue. Las 300 pruebas aprobadas corresponden a nuestra rama funcional, no a una combinación con Eduardo o main.

## Comparación directa con dev-eduardo

Se revisaron 10 archivos modificados por ambas ramas desde su ancestro común. Hay 3 conflictos de texto reproducidos:

- Backend SecurityConfig.java: reglas de acceso público para anticipos/tarjetas y opiniones de barberos. Preservar reglas actuales y agregar solo rutas efectivamente implementadas; no tomar un lado entero.
- Frontend LoginPage.tsx: imports y diseño/acciones del inicio de sesión. Conservar recuperación de contraseña, reserva sin cuenta y las mejoras acordadas.
- Frontend MainLayout.tsx: permisos de catálogo/inventario, grupos desplegables y actualización de pantalla al navegar mediante voz. Conservar los menús CU32/CU33 y resolver también las funciones existentes.

SecurityConfig y LoginPage no fueron modificados por los nuevos CU32/CU33. Los conflictos incluyen diferencias anteriores entre las ramas; no conviene reemplazar un archivo completo por una versión antigua.

En application.properties la mezcla textual es automática, pero Eduardo cambia spring.jpa.hibernate.ddl-auto a update; nuestra rama utiliza validate. Con Flyway como gestor de esquema, mantener una política explícita de migraciones y revisar ese cambio en lugar de aceptar silenciosamente una modificación automática del esquema.

## Colisión confirmada de Flyway

- Nuestra rama: src/main/resources/db/migration/V34__smart_membership_loyalty.sql.
- dev-eduardo: src/main/resources/db/migration/V34__cu31_calificaciones.sql.

CU32/CU33 son identificadores de casos de uso. V34 significa versión 34 de una migración de base de datos y es independiente del número del CU. Flyway registra la versión y checksum en flyway_schema_history. Dos archivos V34 distintos en el mismo proyecto impiden validar/migrar correctamente, aunque Git no detecte un conflicto porque los nombres completos son diferentes.

Antes de integrar ambas ramas, consultar flyway_schema_history en cada entorno relevante. Si nuestra migración no se aplicó allí, se puede coordinar que la de Eduardo mantenga V34 y asignar una versión libre posterior a la nuestra (V35 sería candidata si sigue libre). Si alguna ya se aplicó, no renombrarla ni borrar su historial a ciegas: preparar compatibilidad según el estado real. No se renombraron ni ejecutaron migraciones durante esta revisión; no se modificó Neon.

## Resultado por archivo

| Repositorio | Rama objetivo | Archivo | Mezcla textual |
|---|---|---|---|
| backend | main | `src/main/java/com/example/backend/modulos/servicios_reservas/service/registrar_pago_anticipo/PagoAnticipoService.java` | Sin conflicto de texto |
| backend | main | `src/main/java/com/example/backend/modulos/ventas_caja/service/registrar_venta/VentaService.java` | Sin conflicto de texto |
| backend | dev-eduardo | `src/main/java/com/example/backend/modulos/servicios_reservas/repository/ReservaRepository.java` | Sin conflicto de texto |
| backend | dev-eduardo | `src/main/java/com/example/backend/security/SecurityConfig.java` | CONFLICTO |
| backend | dev-eduardo | `src/main/resources/application.properties` | Sin conflicto de texto |
| frontend | main | `src/app/AppRouter.tsx` | Sin conflicto de texto |
| frontend | main | `src/shared/layouts/MainLayout.tsx` | Sin conflicto de texto |
| frontend | dev-eduardo | `src/app/AppRouter.tsx` | Sin conflicto de texto |
| frontend | dev-eduardo | `src/modulos/gestion_clientes/pages/gestionar_clientes/ClientesListPage.tsx` | Sin conflicto de texto |
| frontend | dev-eduardo | `src/modulos/gestion_empleados/index.ts` | Sin conflicto de texto |
| frontend | dev-eduardo | `src/modulos/seguridad_usuarios/pages/iniciar_sesion/LoginPage.tsx` | CONFLICTO |
| frontend | dev-eduardo | `src/modulos/servicios_reservas/components/solicitar_cita/SolicitudCitaForm.tsx` | Sin conflicto de texto |
| frontend | dev-eduardo | `src/modulos/servicios_reservas/pages/solicitar_cita/MisCitasPage.tsx` | Sin conflicto de texto |
| frontend | dev-eduardo | `src/shared/layouts/MainLayout.tsx` | CONFLICTO |

## Qué falta en los casos de uso

Prioridad para la defensa:

1. CU33: configurar LOYALTY_AI_KEY y LOYALTY_AI_MODEL exclusivamente en el backend y probar una generación real, con consentimiento del cliente. La integración está implementada, pero no se certificó una respuesta del proveedor. Las recomendaciones de planes actuales usan reglas transparentes de historial; la IA genera el borrador comercial, no un modelo predictivo entrenado.
2. Recorrer las pantallas de extremo a extremo con cuentas cliente y recepción: solicitud, pago/activación, reserva, canje, cancelación/devolución, consentimiento y borrador. El build, TypeScript, ESLint y las 300 pruebas no sustituyen ese recorrido manual.
3. Resolver las versiones de migración y los conflictos de integración; ejecutar compilación y suite sobre el resultado integrado.
4. Desplegar backend y frontend compatibles y volver a verificar la web pública. Subir a dev-lucas no actualiza por sí solo el despliegue configurado desde main.

Límites del MVP que deben explicarse:

- Las atenciones cubiertas con créditos todavía no generan liquidaciones de comisión de barbero. Definir la base de comisión antes de ampliar esa integración; no crear ventas duplicadas para simularla.
- Activación y renovación con pago recibido son manuales; no hay suscripción bancaria automática ni reembolso monetario.
- WhatsApp prepara un borrador y abre una conversación; el envío y el registro del resultado son manuales. No se afirma entrega ni lectura automática.
- Sin atenciones históricas reales no hay preferencias suficientes. No presentar datos inventados como análisis real.

No es necesario añadir todas las ampliaciones comerciales para demostrar el MVP, pero hay que declarar sus límites. La prueba real de IA y el recorrido manual son las verificaciones más urgentes.
