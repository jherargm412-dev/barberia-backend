# CU32 — Gestionar membresías y créditos

Nombre comercial: **Smart Membership**.

## Actores

Administrador y recepcionista. El cliente participa mediante su portal de membresías y el consentimiento de WhatsApp.

## Precondiciones

Sesión iniciada y permisos adecuados. Clientes y servicios existentes. Para activar o renovar CU32: caja abierta y pago efectivamente recibido. Para generar mensajes CU33: consentimiento del cliente; la generación con IA requiere credenciales y modelo válidos.

## Flujo principal

Configurar plan → solicitar membresía → registrar pago recibido y activar → canjear créditos en una reserva → consultar saldo e historial. Renovar al vencer o cancelar según las reglas del contrato.

## Reglas y alternativas

Consultar el mapa técnico compartido: [CU32 y CU33](SMART_MEMBERSHIP_LOYALTY.md). Incluye endpoints, archivos, tablas, transacciones, errores, pruebas y límites reales del MVP.

No se modifican las rutas API ni la migración V35 al asignar el código del caso de uso.
