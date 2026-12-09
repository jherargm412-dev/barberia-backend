package com.example.backend.security;

import com.example.backend.modulos.seguridad_usuarios.repository.UsuarioRepository;
import com.example.backend.modulos.seguridad_usuarios.seed.PropiedadesSemilla;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/** Configuración de seguridad esperada (05 §7): API stateless con Bearer JWT. */
@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties({PropiedadesJwt.class, PropiedadesSemilla.class})
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder(@Value("${app.security.bcrypt.fuerza:12}") int fuerza) {
        return new BCryptPasswordEncoder(fuerza);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   JwtService jwtService,
                                                   UsuarioRepository usuarioRepository,
                                                   PermisosService permisosService,
                                                   RestAuthenticationEntryPoint entryPoint,
                                                   RestAccessDeniedHandler accessDeniedHandler) throws Exception {
        // El filtro se instancia aquí (no como bean) para que Boot no lo registre dos veces.
        JwtAuthenticationFilter filtroJwt = new JwtAuthenticationFilter(jwtService, usuarioRepository, permisosService);
        http
                .csrf(csrf -> csrf.disable())
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                        // CU02 (05 §5.5): recuperar contraseña, sin sesión.
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/recuperar", "/api/v1/auth/recuperar/codigo").permitAll()
                        // CU01/CU17: aceptar la invitación por correo, sin sesión.
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/invitacion").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/invitacion").permitAll()
                        // Health check de Railway: solo responde UP/DOWN, sin detalles.
                        .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                        // CU13: catálogo público de servicios, sin sesión.
                        .requestMatchers(HttpMethod.GET, "/api/v1/publico/servicios", "/api/v1/publico/servicios/*").permitAll()
                        // CU23: catálogo público de productos, sin sesión.
                        .requestMatchers(HttpMethod.GET, "/api/v1/publico/productos", "/api/v1/publico/productos/*",
                        "/api/v1/publico/productos/*/imagen").permitAll()
                        // CU12 + CU14 sin cuenta: barberos, horas libres, solicitar la cita y, con el código de su enlace, verla y pagar.
                        .requestMatchers(HttpMethod.GET, "/api/v1/publico/servicios/*/barberos", "/api/v1/publico/disponibilidad",
                                "/api/v1/publico/citas/*").permitAll()

                        .requestMatchers(HttpMethod.POST, "/api/v1/publico/citas", "/api/v1/publico/citas/*/anticipo/qr",
                                "/api/v1/publico/citas/*/anticipo/confirmar-qr").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/publico/citas", "/api/v1/publico/citas/*/anticipo/tarjeta",
                                "/api/v1/publico/citas/*/anticipo/tarjeta/*/confirmacion").permitAll()
                                                // CU31: promedio y opiniones de los barberos, sin sesión.
                        .requestMatchers(HttpMethod.GET, "/api/v1/calificaciones/promedio/*", "/api/v1/calificaciones/opiniones/*").permitAll()
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(filtroJwt, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.origenes}") List<String> origenes) {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(origenes);
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        cfg.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource fuente = new UrlBasedCorsConfigurationSource();
        fuente.registerCorsConfiguration("/api/**", cfg);
        return fuente;
    }
}
