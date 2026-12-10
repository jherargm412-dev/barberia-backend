package com.example.backend.modulos.servicios_reservas.controller.calificacion;

import com.example.backend.modulos.servicios_reservas.dto.calificacion.CalificacionRequest;
import com.example.backend.modulos.servicios_reservas.service.calificacion.CalificacionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import jakarta.validation.Valid;
import com.example.backend.security.UsuarioAutenticado;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/calificaciones")
@RequiredArgsConstructor
public class CalificacionController {

    private final CalificacionService calificacionService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("isAuthenticated()") 
    public void calificar(@Valid @RequestBody CalificacionRequest request, @AuthenticationPrincipal UsuarioAutenticado actor) {
        calificacionService.registrarCalificacion(request, actor);
    }

    @GetMapping("/promedio/{idBarbero}")
    public Double obtenerPromedio(@PathVariable Integer idBarbero) {
        return calificacionService.obtenerPromedio(idBarbero);
    }

    // Endpoint público para que los clientes vean las opiniones (Mapeado a un Map para evitar error 500)
        @GetMapping("/opiniones/{idBarbero}")
    public List<Map<String, Object>> obtenerOpiniones(@PathVariable Integer idBarbero) {
        return calificacionService.obtenerOpiniones(idBarbero).stream()
                .map(c -> {
                    Map<String, Object> map = new java.util.HashMap<>();
                    map.put("idCalificacion", c.getIdCalificacion());
                    map.put("estrellas", c.getEstrellas());
                    map.put("comentario", c.getComentario() != null ? c.getComentario() : "");
                    map.put("fechaRegistro", c.getFechaRegistro().toString());
                    return map;
                })
                .toList();
    }
}