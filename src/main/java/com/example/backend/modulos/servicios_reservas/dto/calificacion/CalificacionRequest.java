package com.example.backend.modulos.servicios_reservas.dto.calificacion;

import lombok.Data;
import jakarta.validation.constraints.*;

@Data
public class CalificacionRequest {
    @NotNull @Positive
    private Integer reservaId;
    @NotNull @Min(1) @Max(5)
    private Integer estrellas;
    @Size(max=300)
    private String comentario;
}
