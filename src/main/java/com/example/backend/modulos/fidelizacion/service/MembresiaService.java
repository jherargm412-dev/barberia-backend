package com.example.backend.modulos.fidelizacion.service;

import com.example.backend.exception.*;
import com.example.backend.security.UsuarioAutenticado;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

/** Transacciones sobre las entidades existentes; SQL parametrizado y bloqueos de fila. */
@Service
@Transactional(readOnly=true)
public class MembresiaService {
    private final JdbcTemplate db;
    public MembresiaService(JdbcTemplate db) { this.db=db; }
    public record Plan(@NotBlank @Size(max=80) String nombre, @Min(1) @Max(3) int meses,
                       @NotNull @DecimalMin("0.01") @Digits(integer=10,fraction=2) BigDecimal precio, @Min(1) @Max(100000) int creditos,
                       @Min(0) @Max(100000) int acumulacion, boolean activo, @NotEmpty Map<Integer,Integer> servicios) {}
    public record Solicitud(@NotNull Integer planId, Integer clienteId) {}
    public record Cobro(@NotNull Integer cajaId, @NotBlank String medio) {}
    public boolean administra() {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        return auth!=null && auth.getAuthorities().stream()
                .anyMatch(a->a.getAuthority().equals("MEMBRESIA_GESTIONAR"));
    }
    public int clientePropio(UsuarioAutenticado actor) {
        var ids=db.queryForList("select id_cliente from cliente where usuario_id=? and activo=true",Integer.class,actor.idUsuario());
        if(ids.isEmpty()) throw new ValidacionNegocioException("Su cuenta todavía no tiene un perfil de cliente activo");
        return ids.getFirst();
    }
    public void comprobarCliente(int cliente,UsuarioAutenticado actor) {
        if(!administra() && clientePropio(actor)!=cliente) throw new AccessDeniedException("Solo puede operar sus propios créditos");
    }
    public Map<String,Object> uno(String sql,Object... args) {
        var rows=db.queryForList(sql,args);
        if(rows.isEmpty()) throw new RecursoNoEncontradoException("Registro no encontrado");
        return rows.getFirst();
    }
    public List<Map<String,Object>> planes() {
        var planes=db.queryForList("select * from plan_membresia where activo=true or ? order by precio,id",administra());
        planes.forEach(p->p.put("servicios",db.queryForList("select ps.servicio_id,ps.costo,s.nombre from plan_servicio ps join servicio s on s.id_servicio=ps.servicio_id where plan_id=? order by s.nombre",p.get("id"))));
        return planes;
    }
    @Transactional
    public void disponibilidadPlan(int id,boolean activo) {
        if(db.update("update plan_membresia set activo=? where id=?",activo,id)==0) throw new RecursoNoEncontradoException("Plan no encontrado");
    }
    @Transactional
    public Map<String,Object> guardarPlan(Integer id,Plan p) {
        if(p.meses()!=1 && p.meses()!=3) throw new ValidacionNegocioException("El período debe ser mensual o trimestral");
        for(var e:p.servicios().entrySet()) {
            if(e.getValue()==null || e.getValue()<1 || e.getValue()>p.creditos()) throw new ValidacionNegocioException("Costo de servicio inválido");
            uno("select id_servicio from servicio where id_servicio=? and activo=true",e.getKey());
        }
        if(id==null) id=db.queryForObject("insert into plan_membresia(nombre,meses,precio,creditos,acumulacion,activo) values(?,?,?,?,?,?) returning id",Integer.class,p.nombre().trim(),p.meses(),p.precio(),p.creditos(),p.acumulacion(),p.activo());
        else {
            uno("select id from plan_membresia where id=? for update",id);
            // No cambiar el contrato de clientes existentes: crear otro plan para nuevas condiciones.
            if(db.queryForObject("select count(*) from membresia where plan_id=?",Long.class,id)>0)
                throw new ConflictoException("Este plan tiene contratos. Cree otro plan para cambiar las condiciones");
            db.update("update plan_membresia set nombre=?,meses=?,precio=?,creditos=?,acumulacion=?,activo=? where id=?",p.nombre().trim(),p.meses(),p.precio(),p.creditos(),p.acumulacion(),p.activo(),id);
            db.update("delete from plan_servicio where plan_id=?",id);
        }
        for(var e:p.servicios().entrySet()) db.update("insert into plan_servicio values(?,?,?)",id,e.getKey(),e.getValue());
        return uno("select * from plan_membresia where id=?",id);
    }
    @Transactional
    public Map<String,Object> solicitar(Solicitud s,UsuarioAutenticado actor) {
        int cliente=s.clienteId()==null?clientePropio(actor):s.clienteId(); comprobarCliente(cliente,actor);
        uno("select id_cliente from cliente where id_cliente=? and activo=true for update",cliente);
        uno("select id from plan_membresia where id=? and activo=true for share",s.planId());
        if(db.queryForObject("select count(*) from membresia where cliente_id=? and estado<>'CANCELADA'",Long.class,cliente)>0)
            throw new ConflictoException("Ya tiene una solicitud o membresía. Puede renovarla o cancelarla");
        int id=db.queryForObject("insert into membresia(cliente_id,plan_id) values(?,?) returning id",Integer.class,cliente,s.planId());
        return uno("select * from membresia where id=?",id);
    }
    public List<Map<String,Object>> contratos(UsuarioAutenticado actor) {
        boolean admin=administra();
        return db.queryForList("select m.*,c.nombre cliente,p.nombre plan,case when m.estado='ACTIVA' and m.vencimiento<(current_timestamp at time zone 'America/La_Paz')::date then 'VENCIDA' else m.estado end estado_visible,case when m.estado='ACTIVA' and m.vencimiento>=(current_timestamp at time zone 'America/La_Paz')::date then m.saldo else 0 end saldo_disponible from membresia m join cliente c on c.id_cliente=m.cliente_id join plan_membresia p on p.id=m.plan_id where ? or c.usuario_id=? order by m.id desc",admin,actor.idUsuario());
    }
    public List<Map<String,Object>> movimientos(int id,UsuarioAutenticado actor) {
        var m=uno("select * from membresia where id=?",id); comprobarCliente((int)m.get("cliente_id"),actor);
        return db.queryForList("select * from movimiento_credito where membresia_id=? order by id desc",id);
    }
    static int acumulados(int saldo,int tope) { return Math.min(saldo,tope); }
    @Transactional
    public Map<String,Object> cobrar(int id,Cobro c,boolean renovar,UsuarioAutenticado actor) {
        if(!Set.of("EFECTIVO","QR").contains(c.medio())) throw new ValidacionNegocioException("Medio permitido: EFECTIVO o QR. Registre únicamente pagos recibidos");
        uno("select id_caja from caja where id_caja=? and estado='ABIERTA' for update",c.cajaId());
        var m=uno("select * from membresia where id=? for update",id);
        String estado=(String)m.get("estado");
        if(renovar ? !estado.equals("ACTIVA") : !estado.equals("PENDIENTE")) throw new ConflictoException("La operación no corresponde al estado actual");
        LocalDate hoy=LocalDate.now(ZoneId.of("America/La_Paz"));
        if(renovar && !((java.sql.Date)m.get("vencimiento")).toLocalDate().isBefore(hoy))
            throw new ConflictoException("Renueve después del vencimiento para conservar ciclos completos");
        var p=uno("select * from plan_membresia where id=?",m.get("plan_id"));
        int anterior=(int)m.get("saldo"), conservados=renovar?acumulados(anterior,(int)p.get("acumulacion")):0;
        if(anterior>conservados) asiento(id,null,"VENCIMIENTO",conservados-anterior,actor.idUsuario());
        int creditos=(int)p.get("creditos"); String tipo=renovar?"RENOVACION":"ACTIVACION";
        db.update("update membresia set estado='ACTIVA',inicio=?,vencimiento=?,saldo=?,precio=?,meses=? where id=?",hoy,hoy.plusMonths((int)p.get("meses")).minusDays(1),conservados+creditos,p.get("precio"),p.get("meses"),id);
        asiento(id,null,tipo,creditos,actor.idUsuario());
        int movimiento=db.queryForObject("insert into movimiento_caja(caja_id,tipo,concepto,monto,medio_pago,fecha,usuario_id) values(?,'INGRESO',?,?,?,current_timestamp,?) returning id_movimiento_caja",Integer.class,c.cajaId(),tipo+" membresía #"+id,p.get("precio"),c.medio(),actor.idUsuario());
        db.update("insert into pago_membresia(membresia_id,movimiento_caja_id,tipo,monto) values(?,?,?,?)",id,movimiento,tipo,p.get("precio"));
        return uno("select * from membresia where id=?",id);
    }
    private void asiento(int id,Integer reserva,String tipo,int cantidad,Integer actor) {
        db.update("insert into movimiento_credito(membresia_id,reserva_id,tipo,cantidad,usuario_id) values(?,?,?,?,?)",id,reserva,tipo,cantidad,actor);
    }
    @Transactional
    public void cancelar(int id,UsuarioAutenticado actor) {
        var m=uno("select * from membresia where id=? for update",id); comprobarCliente((int)m.get("cliente_id"),actor);
        if(m.get("estado").equals("CANCELADA")) return;
        asiento(id,null,"CANCELACION",-(int)m.get("saldo"),actor.idUsuario());
        db.update("update membresia set estado='CANCELADA',saldo=0,cancelada=current_timestamp where id=?",id);
    }
    @Transactional
    public Map<String,Object> canjear(int id,int reserva,UsuarioAutenticado actor) {
        // Orden global: reserva -> membresía. Coincide con el trigger de cancelación.
        var r=uno("select * from reserva where id_reserva=? for update",reserva);
        var m=uno("select * from membresia where id=? for update",id); comprobarCliente((int)m.get("cliente_id"),actor);
        if(!m.get("cliente_id").equals(r.get("cliente_id"))) throw new AccessDeniedException("La reserva pertenece a otro cliente");
        var previo=db.queryForList("select * from movimiento_credito where reserva_id=? and tipo='CANJE'",reserva);
        if(!previo.isEmpty()) {
            if(!previo.getFirst().get("membresia_id").equals(id)) throw new ConflictoException("Reserva cubierta con otra membresía");
            return previo.getFirst();
        }
        if(!m.get("estado").equals("ACTIVA") || ((java.sql.Date)m.get("vencimiento")).toLocalDate().isBefore(((java.sql.Date)r.get("fecha")).toLocalDate())
           || ((java.sql.Date)m.get("vencimiento")).toLocalDate().isBefore(LocalDate.now(ZoneId.of("America/La_Paz"))))
            throw new ConflictoException("La membresía debe estar vigente hoy y en la fecha de la reserva");
        if(!r.get("estado").equals("PENDIENTE") || ((java.sql.Date)r.get("fecha")).toLocalDate().isBefore(LocalDate.now(ZoneId.of("America/La_Paz")))) throw new ConflictoException("Seleccione una reserva pendiente y futura");
        if(db.queryForObject("select count(*) from pago_anticipo where reserva_id=?",Long.class,reserva)>0 || db.queryForObject("select count(*) from nota_venta where reserva_id=?",Long.class,reserva)>0)
            throw new ConflictoException("La reserva ya tiene un cobro");
        var costos=db.queryForList("select costo from plan_servicio where plan_id=? and servicio_id=?",Integer.class,m.get("plan_id"),r.get("servicio_id"));
        if(costos.isEmpty()) throw new ConflictoException("El servicio no está incluido en este plan");
        int costo=costos.getFirst();
        if((int)m.get("saldo")<costo) throw new ConflictoException("Créditos insuficientes");
        db.update("update membresia set saldo=saldo-? where id=?",costo,id);
        asiento(id,reserva,"CANJE",-costo,actor.idUsuario());
        db.update("update reserva set estado='CONFIRMADA' where id_reserva=?",reserva);
        return uno("select * from membresia where id=?",id);
    }
    @Transactional
    public Map<String,Object> guardarContacto(int cliente,String mensaje,String origen,UsuarioAutenticado actor) {
        var permiso=uno("select whatsapp from consentimiento_fidelizacion where cliente_id=? for update",cliente);
        if(!Boolean.TRUE.equals(permiso.get("whatsapp"))) throw new ConflictoException("El consentimiento fue revocado");
        int id=db.queryForObject("insert into contacto_fidelizacion(cliente_id,mensaje,origen,usuario_id) values(?,?,?,?) returning id",Integer.class,cliente,mensaje,origen,actor.idUsuario());
        return uno("select * from contacto_fidelizacion where id=?",id);
    }
    public Map<String,Object> portal(UsuarioAutenticado actor) {
        Map<String,Object> result=new LinkedHashMap<>(); result.put("planes",planes()); result.put("membresias",contratos(actor)); result.put("admin",administra());
        result.put("servicios",db.queryForList("select id_servicio,nombre,precio from servicio where activo=true order by nombre"));
        result.put("reservas",db.queryForList("select r.id_reserva,r.cliente_id,r.fecha,r.hora_inicio,s.nombre servicio,c.nombre cliente from reserva r join servicio s on s.id_servicio=r.servicio_id join cliente c on c.id_cliente=r.cliente_id where r.estado='PENDIENTE' and r.fecha>=(current_timestamp at time zone 'America/La_Paz')::date and (? or c.usuario_id=?) order by r.fecha,r.hora_inicio limit 200",administra(),actor.idUsuario()));
        if(administra()) {
            result.put("clientes",db.queryForList("select id_cliente,nombre from cliente where activo=true order by nombre limit 1000"));
            result.put("cajas",db.queryForList("select id_caja from caja where estado='ABIERTA' order by id_caja"));
            result.put("indicadores",uno("select count(*) filter(where estado='ACTIVA' and vencimiento>=(current_timestamp at time zone 'America/La_Paz')::date) activas, coalesce(sum(precio/meses) filter(where estado='ACTIVA' and vencimiento>=(current_timestamp at time zone 'America/La_Paz')::date),0) mrr, count(*) filter(where estado='ACTIVA' and vencimiento between (current_timestamp at time zone 'America/La_Paz')::date and (current_timestamp at time zone 'America/La_Paz')::date+7) por_vencer, count(*) filter(where cancelada>=current_timestamp-interval '30 days') cancelaciones_30d, count(*) filter(where estado='ACTIVA' and vencimiento<(current_timestamp at time zone 'America/La_Paz')::date) vencidas from membresia"));
            result.put("ingresos",uno("select coalesce(sum(monto) filter(where fecha>=date_trunc('month',current_timestamp)),0) mes, count(*) filter(where tipo='RENOVACION' and fecha>=current_timestamp-interval '30 days') renovaciones_30d from pago_membresia"));
            result.put("abandono",uno("select count(*) filter(where cancelada>=current_timestamp-interval '30 days') cancelaciones_pagadas, count(*) base, coalesce(round(100.0*count(*) filter(where cancelada>=current_timestamp-interval '30 days')/nullif(count(*),0),1),0) porcentaje from membresia m where vencimiento>=(current_timestamp at time zone 'America/La_Paz')::date-30 and exists(select 1 from pago_membresia p where p.membresia_id=m.id)"));
        } else {
            int cliente=clientePropio(actor);
            result.put("consentimiento",db.queryForObject("select coalesce((select whatsapp from consentimiento_fidelizacion where cliente_id=?),false)",Boolean.class,cliente));
        }
        return result;
    }
}
