# Integración para defensa — CU30, CU31, CU32 y CU33

Integración local creada desde origin/main en copias separadas de ambos repositorios. Incluye dev-eduardo y dev-lucas sin reescribir sus ramas. Cambios listos para publicación; el estado remoto se verifica por separado.

## Resoluciones

- Se conserva el historial de clientes de main: validación de cliente, respuesta tipada, formato de hora y consultas sin N+1.
- Se conservan login, reservas sin cuenta, recuperación de contraseña, navegación por voz y los grupos de menú de main.
- Se integran recordatorio de recorte y calificaciones de Eduardo; opiniones públicas devuelven solo la proyección de opinión, no entidades de usuario o cliente.
- Se valida que una calificación pertenezca al cliente autenticado, que la cita esté atendida y tenga barbero, que las estrellas estén entre 1 y 5, y que no se repita. El bloqueo de reserva y la transacción evitan duplicación concurrente.
- El esquema sigue gestionado por Flyway: ddl-auto=validate y validación de migraciones habilitada.
- V34__cu31_calificaciones.sql y V35__smart_membership_loyalty.sql se incluyen juntas.
- Se corrigió el prefijo del cliente HTTP de Smart: la base ya contiene /api/v1 y el módulo solicita /smart, evitando duplicar /api/v1/api/v1.
- Se corrigieron tipos de paginación de empleados y las etiquetas de tipos de contrato que impedían compilar al combinar ambas versiones.
- El banner de recorte no muestra una cuenta de días sin visitas atendidas. Un fallo al cargar opiniones se muestra como error, no como un promedio inventado.

## Validación

- Backend integrado: 307 pruebas aprobadas, cero fallos/errores. Incluye pruebas nuevas de calificación propia, rechazo de cita ajena, duplicados, estrellas, opinión pública y recordatorio.
- Java 21: compilación correcta.
- Frontend integrado: TypeScript y build Vite correctos; ESLint del árbol src sin errores.
- Las pruebas se ejecutaron en PostgreSQL temporal local y esquema cu_test; no contra Neon.
- La IA real requiere LOYALTY_AI_KEY y LOYALTY_AI_MODEL. Sin clave, el sistema distingue claramente las reglas comerciales y las plantillas de una generación de IA.
- La liquidación de comisiones de servicios cubiertos por créditos sigue fuera del alcance del MVP.

## Respaldo y despliegue

Respaldo Neon creado antes de migrar: respaldo-pre-cu30-cu33-20261210, rama br-wispy-grass-am635lv5, a partir de production. Expira el 11 de diciembre de 2026 a las 01:37 (America/La_Paz). No se cambió la conexión de producción a esa copia.

Mantener main con una actualización normal, sin force. Publicar el backend completo (V34 y V35 juntas) y luego el frontend compatible; comprobar health, migraciones y navegación en Render. No se suben .env, cachés ni compilados. Los cambios anteriores de render.yaml de la copia original no forman parte de esta integración.
