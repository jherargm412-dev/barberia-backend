package com.example.backend.modulos.servicios_reservas.repository;

import com.example.backend.modulos.servicios_reservas.entity.Calificacion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface CalificacionRepository extends JpaRepository<Calificacion, Integer> {

    // Verifica si una reserva ya fue calificada (para no calificar dos veces)
    boolean existsByReserva_IdReserva(Integer idReserva);

    // Calcula el promedio de estrellas de un barbero
    @Query("SELECT AVG(c.estrellas) FROM Calificacion c WHERE c.barbero.idEmpleado = :idBarbero")
    Double promedioEstrellasPorBarbero(@Param("idBarbero") Integer idBarbero);

    List<Calificacion> findByBarbero_IdEmpleadoOrderByFechaRegistroDesc(Integer idBarbero);
}
