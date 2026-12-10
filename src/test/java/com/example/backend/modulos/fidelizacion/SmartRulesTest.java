package com.example.backend.modulos.fidelizacion;

import com.example.backend.exception.*;
import com.example.backend.modulos.fidelizacion.service.*;
import com.example.backend.security.UsuarioAutenticado;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import java.math.BigDecimal;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class SmartRulesTest {
    final JdbcTemplate db=mock(JdbcTemplate.class);
    final MembresiaService membresias=mock(MembresiaService.class);
    final UsuarioAutenticado actor=new UsuarioAutenticado(7,"prueba@example.test","Prueba");
    @Test void bloqueaGeneracionAntesDeConsultarHistorialSinConsentimiento() {
        LoyaltyService service=spy(new LoyaltyService(db,membresias,"clave","modelo"));
        doReturn(false).when(service).consentido(1);
        assertThatThrownBy(()->service.generar(1,true,actor)).isInstanceOf(ConflictoException.class);
        verify(service,never()).perfil(anyInt()); verifyNoInteractions(membresias);
    }
    @Test void sinCredencialesNoGuardaUnaPlantillaComoSiFueraIa() {
        LoyaltyService service=spy(new LoyaltyService(db,membresias,"",""));
        doReturn(true).when(service).consentido(1); doReturn(Map.of()).when(service).perfil(1);
        assertThatThrownBy(()->service.generar(1,true,actor)).isInstanceOf(ConflictoException.class).hasMessageContaining("IA no configurada");
        verifyNoInteractions(membresias);
    }
    @Test void plantillaRequiereConsentimientoYConservaOrigenExplicito() {
        LoyaltyService service=spy(new LoyaltyService(db,membresias,"",""));
        doReturn(true).when(service).consentido(1); doReturn(Map.of()).when(service).perfil(1);
        when(membresias.guardarContacto(eq(1),anyString(),eq("PLANTILLA"),eq(actor))).thenReturn(Map.of("origen","PLANTILLA"));
        assertThat(service.generar(1,false,actor)).containsEntry("origen","PLANTILLA");
        verify(membresias).guardarContacto(eq(1),contains("dejar de recibir"),eq("PLANTILLA"),eq(actor));
    }
    @Test void noPuedeOperarOtroClienteAunqueConozcaSuIdentificador() {
        MembresiaService service=spy(new MembresiaService(db));
        doReturn(false).when(service).administra(); doReturn(2).when(service).clientePropio(actor);
        assertThatThrownBy(()->service.comprobarCliente(3,actor)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(db);
    }
    @Test void periodoNoPermitidoNoPersisteUnPlan() {
        var service=new MembresiaService(db);
        assertThatThrownBy(()->service.guardarPlan(null,new MembresiaService.Plan("Club",2,BigDecimal.TEN,4,0,true,Map.of(1,1))))
                .isInstanceOf(ValidacionNegocioException.class);
        verifyNoInteractions(db);
    }
    @Test void noAdmiteResultadoComercialInventado() {
        var service=new LoyaltyService(db,membresias,"","");
        assertThatThrownBy(()->service.resultado(1,"ENVIO_AUTOMATICO")).isInstanceOf(ValidacionNegocioException.class);
        assertThatThrownBy(()->service.resultado(1,null)).isInstanceOf(ValidacionNegocioException.class);
        verifyNoInteractions(db);
    }
}
