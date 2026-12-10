package com.example.backend.modulos.fidelizacion;

import com.example.backend.modulos.seguridad_usuarios.IntegracionBaseTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Flujos reales en PostgreSQL cu_test, con rollback por prueba. */
class SmartControllerIT extends IntegracionBaseTest {
    @Autowired JdbcTemplate db;
    private static final String API="/api/v1/smart";
    private int cliente() { return db.queryForObject("insert into cliente(nombre,activo) values('Cliente prueba Smart',true) returning id_cliente",Integer.class); }
    private int servicio() { return db.queryForObject("select min(id_servicio) from servicio where activo=true",Integer.class); }
    private int plan(String token) throws Exception {
        var r=mockMvc.perform(post(API+"/planes").header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("nombre","Club prueba","meses",1,"precio",80,"creditos",4,"acumulacion",1,"activo",true,"servicios",Map.of(servicio(),2)))))
                .andExpect(status().isOk()).andReturn();
        return leer(r).get("id").asInt();
    }
    private int solicitar(String token,int cliente,int plan) throws Exception {
        return leer(mockMvc.perform(post(API+"/membresias").header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("clienteId",cliente,"planId",plan)))).andExpect(status().isOk()).andReturn()).get("id").asInt();
    }
    private int reserva(int cliente) {
        return db.queryForObject("insert into reserva(cliente_id,servicio_id,fecha,hora_inicio,hora_fin,canal,monto_anticipo,estado,fecha_registro) values(?,?,current_date+1,'10:00','10:30','WEB',6,'PENDIENTE',current_timestamp) returning id_reserva",Integer.class,cliente,servicio());
    }
    private void activar(String token,int id,int caja) throws Exception {
        mockMvc.perform(post(API+"/membresias/"+id+"/activar").header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("cajaId",caja,"medio","EFECTIVO")))).andExpect(status().isOk()).andExpect(jsonPath("$.saldo").value(4));
    }
    @Test void activaCobraCanjeaUnaVezYCancelaDevolviendoCreditos() throws Exception {
        String token=tokenAdmin(); int cliente=cliente(),plan=plan(token),m=solicitar(token,cliente,plan),caja=abrirCaja(token),r=reserva(cliente);
        activar(token,m,caja);
        for(int i=0;i<2;i++) mockMvc.perform(post(API+"/membresias/"+m+"/canjear/"+r).header("Authorization",bearer(token))).andExpect(status().isOk());
        assertThat(db.queryForObject("select saldo from membresia where id=?",Integer.class,m)).isEqualTo(2);
        assertThat(db.queryForObject("select estado from reserva where id_reserva=?",String.class,r)).isEqualTo("CONFIRMADA");
        assertThat(db.queryForObject("select count(*) from movimiento_credito where reserva_id=?",Integer.class,r)).isEqualTo(1);
        assertThat(db.queryForObject("select monto from movimiento_caja where caja_id=?",java.math.BigDecimal.class,caja)).isEqualByComparingTo("80");
        db.update("update reserva set estado='CANCELADA' where id_reserva=?",r);
        db.update("update reserva set estado='CANCELADA' where id_reserva=?",r);
        assertThat(db.queryForObject("select saldo from membresia where id=?",Integer.class,m)).isEqualTo(4);
        assertThat(db.queryForObject("select count(*) from movimiento_credito where reserva_id=? and tipo='DEVOLUCION'",Integer.class,r)).isEqualTo(1);
    }
    @Test void rechazaDobleActivacionYRenovacionAnticipada() throws Exception {
        String token=tokenAdmin(); int m=solicitar(token,cliente(),plan(token)),caja=abrirCaja(token); activar(token,m,caja);
        for(String accion:new String[]{"activar","renovar"}) mockMvc.perform(post(API+"/membresias/"+m+"/"+accion).header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON).content(json(Map.of("cajaId",caja,"medio","EFECTIVO")))).andExpect(status().isConflict());
        assertThat(db.queryForObject("select count(*) from pago_membresia where membresia_id=?",Integer.class,m)).isEqualTo(1);
    }
    @Test void renuevaConAcumulacionLimitadaYAsientoDeVencimiento() throws Exception {
        String token=tokenAdmin(); int m=solicitar(token,cliente(),plan(token)),caja=abrirCaja(token); activar(token,m,caja);
        db.update("update membresia set vencimiento=current_date-1 where id=?",m);
        mockMvc.perform(post(API+"/membresias/"+m+"/renovar").header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON).content(json(Map.of("cajaId",caja,"medio","QR")))).andExpect(status().isOk()).andExpect(jsonPath("$.saldo").value(5));
        assertThat(db.queryForObject("select sum(cantidad) from movimiento_credito where membresia_id=?",Integer.class,m)).isEqualTo(5);
    }
    @Test void rechazaSaldoInsuficienteYReservaAjenaSinModificarMonedero() throws Exception {
        String token=tokenAdmin(); int cliente=cliente(),m=solicitar(token,cliente,plan(token)),caja=abrirCaja(token); activar(token,m,caja);
        db.update("update membresia set saldo=1 where id=?",m);
        mockMvc.perform(post(API+"/membresias/"+m+"/canjear/"+reserva(cliente)).header("Authorization",bearer(token))).andExpect(status().isConflict());
        mockMvc.perform(post(API+"/membresias/"+m+"/canjear/"+reserva(cliente())).header("Authorization",bearer(token))).andExpect(status().isForbidden());
        assertThat(db.queryForObject("select saldo from membresia where id=?",Integer.class,m)).isEqualTo(1);
    }
    @Test void bloqueaMensajesSinConsentimientoYSinCredencialesIa() throws Exception {
        String token=tokenAdmin(); int cliente=cliente();
        mockMvc.perform(post(API+"/loyalty/clientes/"+cliente+"/mensaje?ia=false").header("Authorization",bearer(token))).andExpect(status().isConflict());
        db.update("insert into consentimiento_fidelizacion(cliente_id,whatsapp,usuario_id) values(?,true,?)",cliente,admin().getIdUsuario());
        mockMvc.perform(post(API+"/loyalty/clientes/"+cliente+"/mensaje?ia=true").header("Authorization",bearer(token))).andExpect(status().isConflict());
        assertThat(db.queryForObject("select count(*) from contacto_fidelizacion where cliente_id=?",Integer.class,cliente)).isZero();
    }
    @Test void dashboardSinHistoriaNoInventaPreferencias() throws Exception {
        String token=tokenAdmin(); int cliente=cliente();
        mockMvc.perform(get(API+"/loyalty/clientes/"+cliente).header("Authorization",bearer(token)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.metricas.visitas").value(0))
                .andExpect(jsonPath("$.servicios_preferidos").isEmpty()).andExpect(jsonPath("$.planes_recomendados").isEmpty());
    }
    @Test void exigeAutenticacionYValidaPeriodos() throws Exception {
        mockMvc.perform(get(API+"/membresias")).andExpect(status().isUnauthorized());
        String token=tokenAdmin();
        mockMvc.perform(post(API+"/planes").header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("nombre","Inválido","meses",2,"precio",80,"creditos",4,"acumulacion",1,"activo",true,"servicios",Map.of(servicio(),2)))))
                .andExpect(status().isBadRequest());
    }
    @Test void noPermiteReprogramarUnaReservaCubiertaFueraDeLaVigencia() throws Exception {
        String token=tokenAdmin(); int cliente=cliente(),m=solicitar(token,cliente,plan(token)),caja=abrirCaja(token),r=reserva(cliente);
        activar(token,m,caja);
        mockMvc.perform(post(API+"/membresias/"+m+"/canjear/"+r).header("Authorization",bearer(token))).andExpect(status().isOk());
        String fuera=java.time.LocalDate.now(java.time.ZoneId.of("America/La_Paz")).plusMonths(2).toString();
        mockMvc.perform(put("/api/v1/reservas/"+r+"/reprogramar").header("Authorization",bearer(token)).contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("empleadoId",1,"fecha",fuera,"horaInicio","10:00","horaFin","10:30"))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("La nueva fecha supera el vencimiento de la membresía que cubre la cita"));
    }
}
