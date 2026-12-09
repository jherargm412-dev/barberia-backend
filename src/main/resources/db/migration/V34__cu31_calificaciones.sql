CREATE TABLE calificacion (
    id_calificacion SERIAL PRIMARY KEY,
    reserva_id INT NOT NULL,          -- Para saber qué cita se calificó
    cliente_id INT NOT NULL,          -- Quién calificó
    barbero_id INT NOT NULL,          -- A quién calificó
    estrellas INT NOT NULL CHECK (estrellas BETWEEN 1 AND 5),
    comentario VARCHAR(300),
    fecha_registro TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    
    FOREIGN KEY (reserva_id) REFERENCES reserva(id_reserva),
    FOREIGN KEY (cliente_id) REFERENCES cliente(id_cliente),
    FOREIGN KEY (barbero_id) REFERENCES empleado(id_empleado)
);