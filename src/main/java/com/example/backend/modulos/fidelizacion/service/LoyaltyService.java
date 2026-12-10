package com.example.backend.modulos.fidelizacion.service;

import com.example.backend.exception.*;
import com.example.backend.security.UsuarioAutenticado;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.*;

@Service
@Transactional(readOnly=true)
public class LoyaltyService {
      private final JdbcTemplate db;
    private final MembresiaService membresias;
    private final String apiKey, model, apiUrl;

    public LoyaltyService(
            JdbcTemplate db,
            MembresiaService membresias,
            @Value("${loyalty.ai.key:}") String apiKey,
            @Value("${loyalty.ai.model:}") String model,
            @Value("${loyalty.ai.url}") String apiUrl) {

        this.db = db;
        this.membresias = membresias;
        this.apiKey = apiKey;
        this.model = model;
        this.apiUrl = apiUrl;
    }

    public boolean iaDisponible() {
        return !apiKey.isBlank()
            && !model.isBlank()
            && !apiUrl.isBlank();
    }

    public List<Map<String,Object>> clientes() {
        return db.queryForList("""
          select c.id_cliente,c.nombre,c.telefono,count(r.id_reserva) visitas,max(r.fecha) ultima_visita,
            (current_timestamp at time zone 'America/La_Paz')::date-max(r.fecha) dias_sin_visita,
            coalesce(cf.whatsapp,false) consentimiento,
            case when max(r.fecha) is null then 'SIN_HISTORIAL'
              when (current_timestamp at time zone 'America/La_Paz')::date-max(r.fecha)>45 then 'INACTIVO' else 'ACTIVO' end segmento
          from cliente c left join reserva r on r.cliente_id=c.id_cliente and r.estado='ATENDIDA'
          left join consentimiento_fidelizacion cf on cf.cliente_id=c.id_cliente
          where c.activo=true group by c.id_cliente,cf.whatsapp order by max(r.fecha) nulls first,c.nombre limit 1000
          """);
    }
    public Map<String,Object> perfil(int id) {
        Map<String,Object> p=new LinkedHashMap<>(membresias.uno("select id_cliente,nombre,telefono from cliente where id_cliente=? and activo=true",id));
        p.put("historial",db.queryForList("select r.fecha,r.estado,s.nombre servicio,u.nombre barbero from reserva r join servicio s on s.id_servicio=r.servicio_id left join empleado e on e.id_empleado=r.empleado_id left join usuario u on u.id_usuario=e.usuario_id where r.cliente_id=? order by r.fecha desc,r.hora_inicio desc limit 100",id));
        var metricas=membresias.uno("select count(*) visitas,count(*) filter(where fecha>=(current_timestamp at time zone 'America/La_Paz')::date-90) visitas_90d,max(fecha) ultima_visita,(current_timestamp at time zone 'America/La_Paz')::date-max(fecha) dias_sin_visita from reserva where cliente_id=? and estado='ATENDIDA'",id);
        p.put("metricas",metricas);
        p.put("intervalo_dias",db.queryForObject("select round(avg(dias),1) from (select fecha-lag(fecha) over(order by fecha) dias from reserva where cliente_id=? and estado='ATENDIDA') v where dias>0",java.math.BigDecimal.class,id));
        p.put("servicios_preferidos",db.queryForList("select s.id_servicio,s.nombre,count(*) visitas from reserva r join servicio s on s.id_servicio=r.servicio_id where cliente_id=? and r.estado='ATENDIDA' group by s.id_servicio order by visitas desc,s.nombre limit 3",id));
        p.put("barberos_preferidos",db.queryForList("select e.id_empleado,u.nombre,count(*) visitas from reserva r join empleado e on e.id_empleado=r.empleado_id join usuario u on u.id_usuario=e.usuario_id where cliente_id=? and r.estado='ATENDIDA' group by e.id_empleado,u.nombre order by visitas desc,u.nombre limit 3",id));
        p.put("membresias",db.queryForList("select m.*,p.nombre plan from membresia m join plan_membresia p on p.id=m.plan_id where cliente_id=? order by m.id desc",id));
        // Recomendación trazable: frecuencia atendida y cobertura real del servicio favorito.
        p.put("planes_recomendados",db.queryForList("""
          select p.id,p.nombre,p.precio,p.meses,p.creditos,ps.costo,s.nombre servicio,
          (p.creditos/ps.costo) servicios_por_ciclo,p.precio/p.meses costo_mensual
          from plan_membresia p join plan_servicio ps on ps.plan_id=p.id join servicio s on s.id_servicio=ps.servicio_id
          where p.activo=true and ps.servicio_id=(select servicio_id from reserva where cliente_id=? and estado='ATENDIDA' group by servicio_id order by count(*) desc,servicio_id limit 1)
          and p.creditos/ps.costo>=greatest(1,ceil(?::numeric*p.meses/3))
          order by p.precio/p.meses,p.id limit 3
          """,id,metricas.get("visitas_90d")));
        p.put("consentimiento",consentido(id)); p.put("ia_disponible",iaDisponible());
        p.put("contactos",db.queryForList("select * from contacto_fidelizacion where cliente_id=? order by id desc limit 50",id));
        return p;
    }
    public boolean consentido(int id) {
        return Boolean.TRUE.equals(db.queryForObject("select coalesce((select whatsapp from consentimiento_fidelizacion where cliente_id=?),false)",Boolean.class,id));
    }
    @Transactional
    public void consentimientoPropio(boolean aceptar,UsuarioAutenticado actor) {
        int id=membresias.clientePropio(actor);
        db.update("insert into consentimiento_fidelizacion(cliente_id,whatsapp,usuario_id) values(?,?,?) on conflict(cliente_id) do update set whatsapp=excluded.whatsapp,usuario_id=excluded.usuario_id,fecha=current_timestamp",id,aceptar,actor.idUsuario());
    }
    /** No mantiene una transacción mientras espera la red. Persiste mediante otro bean transaccional. */
    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public Map<String,Object> generar(int id,boolean usarIa,UsuarioAutenticado actor) {
        if(!consentido(id)) throw new ConflictoException("El cliente debe autorizar WhatsApp desde su portal antes de generar comunicaciones");
        var p=perfil(id);
        String mensaje;
        if(usarIa) {
            if(!iaDisponible()) throw new ConflictoException("IA no configurada. Configure LOYALTY_AI_KEY y LOYALTY_AI_MODEL en el servidor");
            // Solo métricas agregadas: no se transfieren identidad, teléfono ni historial individual.
            String datos="Métricas verificadas: "+p.get("metricas")+"; intervalo entre visitas: "+p.get("intervalo_dias")+". Planes compatibles disponibles: "+((List<?>)p.get("planes_recomendados")).size();
            var factory=new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build());
            factory.setReadTimeout(Duration.ofSeconds(25));
            try {
                Map<String, Object> payload = new LinkedHashMap<>();

payload.put("model", model);
payload.put("max_completion_tokens", 600);

payload.put("messages", List.of(
    Map.of(
        "role", "system",
        "content", "Eres asesor comercial de House of Cut. "
            + "Redacta un mensaje WhatsApp en español, máximo 80 palabras. "
            + "Invita a reservar y explica si conviene consultar membresías según la frecuencia. "
            + "No inventes servicios, descuentos, precios, disponibilidad ni garantías. "
            + "No incluyas datos personales ni afirmes que una reserva existe. "
            + "Termina indicando que puede dejar de recibir mensajes. "
            + "Devuelve solo el texto."
    ),
    Map.of(
        "role", "user",
        "content", datos
    )
));

if ("api.openai.com".equalsIgnoreCase(
        java.net.URI.create(apiUrl).getHost())) {
    payload.put("store", false);
}

Map<?, ?> body = RestClient.builder()
        .requestFactory(factory)
        .build()
        .post()
        .uri(apiUrl)
        .header("Authorization", "Bearer " + apiKey)
        .body(payload)
        .retrieve()
        .body(Map.class);
                if(body==null) throw new IllegalStateException();
                var choices=(List<?>)body.get("choices"); var choice=(Map<?,?>)choices.getFirst();
                mensaje=(String)((Map<?,?>)choice.get("message")).get("content");
                if(!"stop".equals(choice.get("finish_reason")) || mensaje==null || mensaje.isBlank() || mensaje.length()>1800) throw new IllegalStateException();
            } catch(Exception e) { throw new ConflictoException("No se pudo generar el mensaje con IA. Revise configuración, saldo del proveedor y conexión; no se guardó un resultado simulado"); }
        } else {
            mensaje="Hola, te saludamos de House of Cut. ¿Te gustaría coordinar tu próxima visita? Podemos ayudarte a elegir un servicio y revisar si una membresía se adapta a tu frecuencia. Responde para consultar horarios. Si prefieres dejar de recibir mensajes, avísanos.";
        }
        return membresias.guardarContacto(id,mensaje,usarIa?"IA":"PLANTILLA",actor);
    }
    public Map<String,Object> dashboard() {
        Map<String,Object> result=new LinkedHashMap<>(); result.put("clientes",clientes()); result.put("ia_disponible",iaDisponible());
        result.put("resultados",db.queryForList("select resultado,count(*) cantidad from contacto_fidelizacion group by resultado order by resultado"));
        result.put("vencimientos",db.queryForList("select m.id,c.nombre,m.vencimiento,m.saldo from membresia m join cliente c on c.id_cliente=m.cliente_id where m.estado='ACTIVA' and m.vencimiento between (current_timestamp at time zone 'America/La_Paz')::date and (current_timestamp at time zone 'America/La_Paz')::date+7 order by m.vencimiento"));
        return result;
    }
    @Transactional
    public void resultado(int id,String resultado) {
        if(resultado==null || !Set.of("CONTACTADO","RESPONDIO","CONVERTIDO","DESCARTADO").contains(resultado)) throw new ValidacionNegocioException("Resultado inválido");
        if(db.update("update contacto_fidelizacion set resultado=? where id=?",resultado,id)==0) throw new RecursoNoEncontradoException("Contacto no encontrado");
    }
}
