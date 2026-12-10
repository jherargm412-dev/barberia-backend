package com.example.backend.modulos.servicios_reservas.service.notificacion;

import com.example.backend.modulos.servicios_reservas.entity.Reserva;
import com.example.backend.modulos.servicios_reservas.repository.ReservaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

@Service
@ConditionalOnProperty(name="app.tareas.activas", havingValue="true", matchIfMissing=true)
@RequiredArgsConstructor
public class NotificacionService {

    private final ReservaRepository reservaRepository;

    /**
     * CU30: Se ejecuta todos los días a las 08:00 AM.
     * Busca a los clientes que no han vuelto en 20 días o más.
     */
    @Scheduled(cron = "0 0 8 * * ?", zone="America/La_Paz")
    public void notificarReCorte() {
        List<Reserva> ultimasReservas = reservaRepository.ultimasReservasAtendidas();
        LocalDate hoy = LocalDate.now(java.time.ZoneId.of("America/La_Paz"));

        for (Reserva reserva : ultimasReservas) {
            long dias = ChronoUnit.DAYS.between(reserva.getFecha(), hoy);
            
            // Si han pasado 20 días o más, registramos en consola (o podrías guardar en bitácora)
            if (dias >= 20) {
                System.out.println("Cliente " + reserva.getCliente().getNombre() + " necesita re-corte. Han pasado " + dias + " días.");
            }
        }
    }
}