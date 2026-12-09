package com.example.backend.modulos.servicios_reservas.service.calificacion;

import com.example.backend.modulos.servicios_reservas.dto.calificacion.CalificacionRequest;
import com.example.backend.modulos.servicios_reservas.entity.Calificacion;
import com.example.backend.modulos.servicios_reservas.entity.Reserva;
import com.example.backend.modulos.servicios_reservas.repository.CalificacionRepository;
import com.example.backend.modulos.servicios_reservas.repository.ReservaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CalificacionService {

    private final CalificacionRepository calificacionRepository;
    private final ReservaRepository reservaRepository;

    public void registrarCalificacion(CalificacionRequest request) {
        // Validar que la reserva exista
        Reserva reserva = reservaRepository.findById(request.getReservaId())
                .orElseThrow(() -> new RuntimeException("Reserva no encontrada"));

        // Validar que la reserva esté ATENDIDA
        if (!"ATENDIDA".equals(reserva.getEstado())) {
            throw new RuntimeException("Solo se pueden calificar citas atendidas");
        }

        // Validar que no haya sido calificada ya
        if (calificacionRepository.existsByReserva_IdReserva(request.getReservaId())) {
            throw new RuntimeException("Esta cita ya fue calificada");
        }

        // Crear la calificación
        Calificacion calificacion = new Calificacion();
        calificacion.setReserva(reserva);
        calificacion.setCliente(reserva.getCliente());
        calificacion.setBarbero(reserva.getEmpleado());
        calificacion.setEstrellas(request.getEstrellas());
        calificacion.setComentario(request.getComentario());

        calificacionRepository.save(calificacion);
    }

        /** CU31: Obtiene el promedio de estrellas de un barbero */
        public Double obtenerPromedio(Integer idBarbero) {
        Double promedio = calificacionRepository.promedioEstrellasPorBarbero(idBarbero);
        // Si el barbero no tiene calificaciones, devolvemos 0.0 en lugar de null
        return promedio != null ? promedio : 0.0;
    }

        public List<Calificacion> obtenerOpiniones(Integer idBarbero) {
        return calificacionRepository.findByBarbero_IdEmpleadoOrderByFechaRegistroDesc(idBarbero);
    }
}
