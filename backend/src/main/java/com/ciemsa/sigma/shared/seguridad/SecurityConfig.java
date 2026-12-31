package com.ciemsa.sigma.shared.seguridad;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.RequestCacheConfigurer;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

/**
 * Seguridad de la API (RF-20, HU-01): sesión por cookie HttpOnly y protección CSRF. La API exige
 * sesión salvo el login y el ping; el frontend (index.html y sus assets) es público. Los permisos
 * por rol se declaran en cada endpoint con @PreAuthorize y se verifican en cada pedido.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

  private static final String SESION = "/api/v1/sesion";

  /** Una OT, para las acciones de CU-5. */
  private static final String ORDENES = "/api/v1/ordenes/*";

  /** Canal simulado (#183): solo existe si se habilita por propiedad. */
  private static final String CANAL_SIMULADO = "/api/v1/canales/simulado/**";

  /**
   * Webhook de Telegram (#183): sin sesión ni CSRF, solo ese método y esa ruta exactos. Lo
   * autentica el header secreto, que controla el controller antes de leer el cuerpo. Un navegador
   * no puede mandar ese header a otro origen sin un preflight de CORS, que no habilitamos.
   */
  private static final String WEBHOOK_TELEGRAM = "/api/v1/canales/telegram/webhook";

  @Bean
  SecurityFilterChain securityFilterChain(
      HttpSecurity http, ManejadorErroresSeguridad manejadorErrores) throws Exception {
    http.authorizeHttpRequests(
            auth ->
                auth.requestMatchers("/error")
                    .permitAll()
                    .requestMatchers("/api/v1/ping", "/actuator/health")
                    .permitAll()
                    .requestMatchers(HttpMethod.POST, SESION)
                    .permitAll()
                    .requestMatchers(HttpMethod.POST, WEBHOOK_TELEGRAM)
                    .permitAll()
                    // CU-5 (#167): el rol se verifica también acá, antes de leer el cuerpo, para
                    // que otro rol reciba 403 aunque el cuerpo sea inválido. @PreAuthorize corre
                    // después de validar el @RequestBody y respondería 400. El permiso sigue
                    // declarado en cada controller.
                    .requestMatchers(HttpMethod.POST, ORDENES + "/validar", ORDENES + "/observar")
                    .hasRole("JEFATURA")
                    .requestMatchers(HttpMethod.POST, ORDENES + "/verificacion")
                    .hasAnyRole("OPERADOR", "JEFATURA")
                    // Canal simulado (#183): igual, el rol antes de leer el cuerpo
                    .requestMatchers(CANAL_SIMULADO)
                    .hasAnyRole("OPERADOR", "JEFATURA")
                    // La API y el resto de Actuator, con sesión; los permisos por rol, en cada
                    // endpoint. Lo demás es el frontend (#96): index.html, sus assets y las rutas
                    // de React, que no traen datos y tienen que cargar antes del login.
                    .requestMatchers("/api/**", "/actuator/**")
                    .authenticated()
                    .anyRequest()
                    .permitAll())
        .formLogin(
            login ->
                login
                    .loginPage(SESION)
                    .usernameParameter("correo")
                    .passwordParameter("contrasena")
                    .successHandler((request, response, auth) -> response.setStatus(204))
                    .failureHandler(manejadorErrores))
        .logout(
            logout ->
                logout
                    .logoutRequestMatcher(
                        PathPatternRequestMatcher.pathPattern(HttpMethod.DELETE, SESION))
                    .logoutSuccessHandler(
                        new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT))
                    .deleteCookies("JSESSIONID"))
        .csrf(
            csrf ->
                csrf.spa()
                    .ignoringRequestMatchers(
                        PathPatternRequestMatcher.pathPattern(HttpMethod.POST, WEBHOOK_TELEGRAM)))
        .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class)
        .addFilterAfter(new UsuarioEnLogFilter(), SecurityContextHolderFilter.class)
        .requestCache(RequestCacheConfigurer::disable)
        .exceptionHandling(
            ex ->
                ex.authenticationEntryPoint(manejadorErrores)
                    .accessDeniedHandler(manejadorErrores));
    return http.build();
  }

  /** Contraseñas con hash BCrypt, nunca en texto plano (CU-12). */
  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }

  /**
   * Login contra la base (CU-12): el bloqueo se verifica antes de la contraseña (4c sale aunque sea
   * correcta) y la cuenta desactivada después (4b solo se revela con la contraseña correcta).
   */
  @Bean
  DaoAuthenticationProvider authenticationProvider(
      UserDetailsService userDetailsService, PasswordEncoder passwordEncoder) {
    DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);
    provider.setPasswordEncoder(passwordEncoder);
    provider.setPreAuthenticationChecks(SecurityConfig::verificarBloqueo);
    provider.setPostAuthenticationChecks(SecurityConfig::verificarActiva);
    return provider;
  }

  private static void verificarBloqueo(UserDetails usuario) {
    if (usuario instanceof UsuarioAutenticado autenticado && !autenticado.isAccountNonLocked()) {
      throw new CuentaBloqueadaException(autenticado.getBloqueadoHasta());
    }
  }

  private static void verificarActiva(UserDetails usuario) {
    if (!usuario.isEnabled()) {
      throw new DisabledException("Cuenta desactivada");
    }
  }
}
