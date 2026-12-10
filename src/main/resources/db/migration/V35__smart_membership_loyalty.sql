-- Sin semillas comerciales: todos los planes y movimientos son operaciones reales.
CREATE TABLE plan_membresia (
 id SERIAL PRIMARY KEY, nombre VARCHAR(80) NOT NULL, meses INTEGER NOT NULL CHECK(meses IN (1,3)),
 precio NUMERIC(12,2) NOT NULL CHECK(precio>0), creditos INTEGER NOT NULL CHECK(creditos>0),
 acumulacion INTEGER NOT NULL DEFAULT 0 CHECK(acumulacion>=0), activo BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE plan_servicio (
 plan_id INTEGER NOT NULL REFERENCES plan_membresia(id), servicio_id INTEGER NOT NULL REFERENCES servicio(id_servicio),
 costo INTEGER NOT NULL CHECK(costo>0), PRIMARY KEY(plan_id,servicio_id)
);
CREATE TABLE membresia (
 id SERIAL PRIMARY KEY, cliente_id INTEGER NOT NULL REFERENCES cliente(id_cliente),
 plan_id INTEGER NOT NULL REFERENCES plan_membresia(id), estado VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'
 CHECK(estado IN ('PENDIENTE','ACTIVA','CANCELADA')), inicio DATE, vencimiento DATE,
 saldo INTEGER NOT NULL DEFAULT 0 CHECK(saldo>=0), precio NUMERIC(12,2), meses INTEGER,
 creada TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, cancelada TIMESTAMP
);
CREATE UNIQUE INDEX membresia_cliente_vigente ON membresia(cliente_id) WHERE estado <> 'CANCELADA';
CREATE TABLE movimiento_credito (
 id SERIAL PRIMARY KEY, membresia_id INTEGER NOT NULL REFERENCES membresia(id),
 reserva_id INTEGER REFERENCES reserva(id_reserva), tipo VARCHAR(15) NOT NULL
 CHECK(tipo IN ('ACTIVACION','RENOVACION','CANJE','DEVOLUCION','VENCIMIENTO','CANCELACION')),
 cantidad INTEGER NOT NULL, fecha TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 usuario_id INTEGER REFERENCES usuario(id_usuario), UNIQUE(reserva_id,tipo)
);
CREATE TABLE pago_membresia (
 id SERIAL PRIMARY KEY, membresia_id INTEGER NOT NULL REFERENCES membresia(id),
 movimiento_caja_id INTEGER NOT NULL UNIQUE REFERENCES movimiento_caja(id_movimiento_caja),
 tipo VARCHAR(15) NOT NULL CHECK(tipo IN ('ACTIVACION','RENOVACION')),
 monto NUMERIC(12,2) NOT NULL CHECK(monto>0), fecha TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE consentimiento_fidelizacion (
 cliente_id INTEGER PRIMARY KEY REFERENCES cliente(id_cliente), whatsapp BOOLEAN NOT NULL DEFAULT FALSE,
 fecha TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, usuario_id INTEGER NOT NULL REFERENCES usuario(id_usuario)
);
CREATE TABLE contacto_fidelizacion (
 id SERIAL PRIMARY KEY, cliente_id INTEGER NOT NULL REFERENCES cliente(id_cliente),
 mensaje VARCHAR(2000) NOT NULL, origen VARCHAR(20) NOT NULL,
 resultado VARCHAR(20) NOT NULL DEFAULT 'BORRADOR'
 CHECK(resultado IN ('BORRADOR','CONTACTADO','RESPONDIO','CONVERTIDO','DESCARTADO')),
 fecha TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, usuario_id INTEGER NOT NULL REFERENCES usuario(id_usuario)
);
CREATE INDEX movimiento_credito_membresia ON movimiento_credito(membresia_id,fecha);
CREATE INDEX contacto_fidelizacion_cliente ON contacto_fidelizacion(cliente_id,fecha);

-- La reserva permanece en el flujo existente. Cancelar devuelve una sola vez los créditos.
CREATE FUNCTION smart_cancelacion() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE mov RECORD;
BEGIN
 IF NEW.estado='CANCELADA' AND OLD.estado<>'CANCELADA' THEN
  SELECT * INTO mov FROM movimiento_credito WHERE reserva_id=NEW.id_reserva AND tipo='CANJE';
  IF FOUND THEN
   PERFORM 1 FROM membresia WHERE id=mov.membresia_id FOR UPDATE;
   IF EXISTS(SELECT 1 FROM membresia WHERE id=mov.membresia_id AND estado='ACTIVA' AND vencimiento>=(current_timestamp at time zone 'America/La_Paz')::date) THEN
    INSERT INTO movimiento_credito(membresia_id,reserva_id,tipo,cantidad)
     VALUES(mov.membresia_id,NEW.id_reserva,'DEVOLUCION',-mov.cantidad) ON CONFLICT DO NOTHING;
    IF FOUND THEN UPDATE membresia SET saldo=saldo-mov.cantidad WHERE id=mov.membresia_id; END IF;
   END IF;
  END IF;
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER smart_cancelacion AFTER UPDATE OF estado ON reserva FOR EACH ROW EXECUTE FUNCTION smart_cancelacion();

-- Protección contra doble cobro, incluso desde los módulos anteriores.
CREATE FUNCTION smart_evitar_doble_cobro() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
 PERFORM 1 FROM reserva WHERE id_reserva=NEW.reserva_id FOR UPDATE;
 IF EXISTS(SELECT 1 FROM movimiento_credito WHERE reserva_id=NEW.reserva_id AND tipo='CANJE') THEN
  RAISE EXCEPTION 'La reserva ya está cubierta por créditos de membresía';
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER smart_anticipo BEFORE INSERT ON pago_anticipo FOR EACH ROW EXECUTE FUNCTION smart_evitar_doble_cobro();
CREATE TRIGGER smart_venta BEFORE INSERT ON nota_venta FOR EACH ROW WHEN(NEW.reserva_id IS NOT NULL) EXECUTE FUNCTION smart_evitar_doble_cobro();

INSERT INTO permiso(accion,descripcion) VALUES
 ('MEMBRESIA_GESTIONAR','Administrar planes, cobros y membresías'),
 ('MEMBRESIA_USAR','Portal propio de membresías y créditos'),
 ('FIDELIZACION_GESTIONAR','Analizar fidelización y preparar comunicaciones con consentimiento');
INSERT INTO rol_permiso(rol_id,permiso_id)
 SELECT r.id_rol,p.id_permiso FROM rol r CROSS JOIN permiso p
 WHERE (r.nombre='Administrador' AND p.accion IN ('MEMBRESIA_GESTIONAR','MEMBRESIA_USAR','FIDELIZACION_GESTIONAR'))
 OR (r.nombre='Recepcionista' AND p.accion IN ('MEMBRESIA_GESTIONAR','FIDELIZACION_GESTIONAR'))
 OR (r.nombre='Cliente' AND p.accion='MEMBRESIA_USAR');
