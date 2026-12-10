package com.example.backend.modulos.servicios_reservas;

import com.example.backend.modulos.seguridad_usuarios.IntegracionBaseTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import java.util.Map;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CalificacionControllerIT extends IntegracionBaseTest {
    @Autowired JdbcTemplate db;
    private int cita(boolean propia,String estado) {
        int usuario=admin().getIdUsuario();
        int cliente=db.queryForObject("insert into cliente(usuario_id,nombre,activo) values(?,'Cliente prueba',true) returning id_cliente",Integer.class,propia?usuario:null);
        int empleado=db.queryForObject("insert into empleado(usuario_id,tipo_contrato) values(?,'ASALARIADO') on conflict(usuario_id) do update set usuario_id=excluded.usuario_id returning id_empleado",Integer.class,usuario);
        int servicio=db.queryForObject("select min(id_servicio) from servicio",Integer.class);
        return db.queryForObject("insert into reserva(cliente_id,empleado_id,servicio_id,fecha,hora_inicio,hora_fin,canal,estado,monto_anticipo,fecha_registro) values(?,?,?,current_date,'09:00','09:30','WEB',?,0,current_timestamp) returning id_reserva",Integer.class,cliente,empleado,servicio,estado);
    }
    @Test void calificaPropiaUnaVezYExponeSoloOpinionPublica() throws Exception {
        String token=tokenAdmin(); int reserva=cita(true,"ATENDIDA");
        var body=json(Map.of("reservaId",reserva,"estrellas",5,"comentario","Buen servicio"));
        mockMvc.perform(post("/api/v1/calificaciones").header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/calificaciones").header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict());
        int empleado=db.queryForObject("select empleado_id from reserva where id_reserva=?",Integer.class,reserva);
        mockMvc.perform(get("/api/v1/calificaciones/opiniones/"+empleado)).andExpect(status().isOk()).andExpect(jsonPath("$[0].comentario").value("Buen servicio")).andExpect(jsonPath("$[0].cliente").doesNotExist()).andExpect(jsonPath("$[0].reserva").doesNotExist());
    }
    @Test void rechazaCalificarCitaAjena() throws Exception {
        String token=tokenAdmin(); int reserva=cita(false,"ATENDIDA");
        mockMvc.perform(post("/api/v1/calificaciones").header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON).content(json(Map.of("reservaId",reserva,"estrellas",4)))).andExpect(status().isForbidden());
    }
    @Test void exigeAtencionYValidaEstrellas() throws Exception {
        String token=tokenAdmin(); int reserva=cita(true,"PENDIENTE");
        mockMvc.perform(post("/api/v1/calificaciones").header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON).content(json(Map.of("reservaId",reserva,"estrellas",5)))).andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/calificaciones").header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON).content(json(Map.of("reservaId",reserva,"estrellas",0)))).andExpect(status().isBadRequest());
    }
    @Test void recordatorioPropioYAutenticacion() throws Exception {
        mockMvc.perform(post("/api/v1/calificaciones").contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        String token=tokenAdmin(); cita(true,"ATENDIDA");
        mockMvc.perform(get("/api/v1/clientes/necesita-recorte").header("Authorization",bearer(token))).andExpect(status().isOk()).andExpect(jsonPath("$.necesita").value(false));
    }
}
