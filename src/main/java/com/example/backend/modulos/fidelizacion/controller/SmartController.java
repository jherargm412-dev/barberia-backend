package com.example.backend.modulos.fidelizacion.controller;

import com.example.backend.modulos.fidelizacion.service.*;
import com.example.backend.security.UsuarioAutenticado;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/v1/smart")
public class SmartController {
    private final MembresiaService membresias; private final LoyaltyService loyalty;
    public SmartController(MembresiaService membresias,LoyaltyService loyalty) { this.membresias=membresias;this.loyalty=loyalty; }
    @GetMapping("/membresias") @PreAuthorize("hasAnyAuthority('MEMBRESIA_GESTIONAR','MEMBRESIA_USAR')")
    public Map<String,Object> portal(@AuthenticationPrincipal UsuarioAutenticado actor) { return membresias.portal(actor); }
    @PostMapping("/planes") @PreAuthorize("hasAuthority('MEMBRESIA_GESTIONAR')")
    public Map<String,Object> crear(@Valid @RequestBody MembresiaService.Plan p) { return membresias.guardarPlan(null,p); }
    @PutMapping("/planes/{id}") @PreAuthorize("hasAuthority('MEMBRESIA_GESTIONAR')")
    public Map<String,Object> editar(@PathVariable int id,@Valid @RequestBody MembresiaService.Plan p) { return membresias.guardarPlan(id,p); }
    public record Disponibilidad(boolean activo) {}
    @PatchMapping("/planes/{id}") @PreAuthorize("hasAuthority('MEMBRESIA_GESTIONAR')")
    public void disponibilidad(@PathVariable int id,@RequestBody Disponibilidad p) { membresias.disponibilidadPlan(id,p.activo()); }
    @PostMapping("/membresias") @PreAuthorize("hasAnyAuthority('MEMBRESIA_GESTIONAR','MEMBRESIA_USAR')")
    public Map<String,Object> solicitar(@Valid @RequestBody MembresiaService.Solicitud s,@AuthenticationPrincipal UsuarioAutenticado actor) { return membresias.solicitar(s,actor); }
    @PostMapping("/membresias/{id}/activar") @PreAuthorize("hasAuthority('MEMBRESIA_GESTIONAR')")
    public Map<String,Object> activar(@PathVariable int id,@Valid @RequestBody MembresiaService.Cobro c,@AuthenticationPrincipal UsuarioAutenticado actor) { return membresias.cobrar(id,c,false,actor); }
    @PostMapping("/membresias/{id}/renovar") @PreAuthorize("hasAuthority('MEMBRESIA_GESTIONAR')")
    public Map<String,Object> renovar(@PathVariable int id,@Valid @RequestBody MembresiaService.Cobro c,@AuthenticationPrincipal UsuarioAutenticado actor) { return membresias.cobrar(id,c,true,actor); }
    @PostMapping("/membresias/{id}/cancelar") @PreAuthorize("hasAnyAuthority('MEMBRESIA_GESTIONAR','MEMBRESIA_USAR')")
    public void cancelar(@PathVariable int id,@AuthenticationPrincipal UsuarioAutenticado actor) { membresias.cancelar(id,actor); }
    @PostMapping("/membresias/{id}/canjear/{reserva}") @PreAuthorize("hasAnyAuthority('MEMBRESIA_GESTIONAR','MEMBRESIA_USAR')")
    public Map<String,Object> canjear(@PathVariable int id,@PathVariable int reserva,@AuthenticationPrincipal UsuarioAutenticado actor) { return membresias.canjear(id,reserva,actor); }
    @GetMapping("/membresias/{id}/movimientos") @PreAuthorize("hasAnyAuthority('MEMBRESIA_GESTIONAR','MEMBRESIA_USAR')")
    public List<Map<String,Object>> movimientos(@PathVariable int id,@AuthenticationPrincipal UsuarioAutenticado actor) { return membresias.movimientos(id,actor); }
    @PutMapping("/consentimiento") @PreAuthorize("hasAuthority('MEMBRESIA_USAR')")
    public void consentimiento(@RequestBody Consentimiento c,@AuthenticationPrincipal UsuarioAutenticado actor) { loyalty.consentimientoPropio(c.aceptar(),actor); }
    public record Consentimiento(boolean aceptar) {}
    @GetMapping("/loyalty") @PreAuthorize("hasAuthority('FIDELIZACION_GESTIONAR')")
    public Map<String,Object> dashboard() { return loyalty.dashboard(); }
    @GetMapping("/loyalty/clientes/{id}") @PreAuthorize("hasAuthority('FIDELIZACION_GESTIONAR')")
    public Map<String,Object> perfil(@PathVariable int id) { return loyalty.perfil(id); }
    @PostMapping("/loyalty/clientes/{id}/mensaje") @PreAuthorize("hasAuthority('FIDELIZACION_GESTIONAR')")
    public Map<String,Object> mensaje(@PathVariable int id,@RequestParam(defaultValue="true") boolean ia,@AuthenticationPrincipal UsuarioAutenticado actor) { return loyalty.generar(id,ia,actor); }
    public record Resultado(String resultado) {}
    @PatchMapping("/loyalty/contactos/{id}") @PreAuthorize("hasAuthority('FIDELIZACION_GESTIONAR')")
    public void resultado(@PathVariable int id,@RequestBody Resultado r) { loyalty.resultado(id,r.resultado()); }
}
