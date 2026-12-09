package com.example.backend.modulos.servicios_reservas.dto.calificacion;

import lombok.Data;

@Data
public class CalificacionRequest {
    private Integer reservaId;
    private Integer estrellas;
    private String comentario;
}
