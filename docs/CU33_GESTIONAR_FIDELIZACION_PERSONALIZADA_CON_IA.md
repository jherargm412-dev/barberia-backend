# CU33 — Gestionar fidelización personalizada con IA

Nombre comercial: **Smart Loyalty AI**.

## Actores

Administrador y recepcionista. El cliente participa mediante su portal de membresías y el consentimiento de WhatsApp.

## Precondiciones

Sesión iniciada y permisos adecuados. Clientes y servicios existentes. Para activar o renovar CU32: caja abierta y pago efectivamente recibido. Para generar mensajes CU33: consentimiento del cliente; la generación con IA requiere credenciales y modelo válidos.

## Flujo principal

Seleccionar cliente → analizar historial real y preferencias → consultar recomendaciones y vencimientos → verificar consentimiento → generar borrador con IA o plantilla identificada → revisar y abrir WhatsApp manualmente → registrar resultado.

## Reglas y alternativas

Consultar el mapa técnico compartido: [CU32 y CU33](SMART_MEMBERSHIP_LOYALTY.md). Incluye endpoints, archivos, tablas, transacciones, errores, pruebas y límites reales del MVP.

No se modifican las rutas API ni la migración V35 al asignar el código del caso de uso.
