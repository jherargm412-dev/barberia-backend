package com.example.backend.modulos.servicios_reservas.service.calificacion;

import com.example.backend.modulos.servicios_reservas.dto.calificacion.CalificacionRequest;
import com.example.backend.modulos.servicios_reservas.entity.Calificacion;
import com.example.backend.modulos.servicios_reservas.entity.Reserva;
import com.example.backend.modulos.servicios_reservas.repository.CalificacionRepository;
import com.example.backend.modulos.servicios_reservas.repository.ReservaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import com.example.backend.security.UsuarioAutenticado;
import com.example.backend.exception.ConflictoException;
import com.example.backend.exception.RecursoNoEncontradoException;

@Service
@RequiredArgsConstructor
public class CalificacionService {

    private final CalificacionRepository calificacionRepository;
    private final ReservaRepository reservaRepository;

    @Transactional
    public void registrarCalificacion(CalificacionRequest request, UsuarioAutenticado actor) {
        // Validar que la reserva exista
        Reserva reserva = reservaRepository.bloquear(request.getReservaId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Reserva no encontrada"));

        if (reserva.getCliente().getUsuario() == null || !reserva.getCliente().getUsuario().getIdUsuario().equals(actor.idUsuario())) {
            throw new AccessDeniedException("Solo puede calificar sus propias citas");
        }
        if (reserva.getEmpleado() == null) throw new ConflictoException("La cita no tiene barbero asignado");

        // Validar que la reserva esté ATENDIDA
        if (!"ATENDIDA".equals(reserva.getEstado())) {
            throw new ConflictoException("Solo se pueden calificar citas atendidas");
        }

        // Validar que no haya sido calificada ya
        if (calificacionRepository.existsByReserva_IdReserva(request.getReservaId())) {
            throw new ConflictoException("Esta cita ya fue calificada");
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
