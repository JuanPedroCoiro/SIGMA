package com.ciemsa.sigma.administracion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import com.ciemsa.sigma.shared.seguridad.Rol;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class UsuarioTest {

  private static final Instant AHORA = Instant.parse("2026-10-22T13:00:00Z");
  private static final Duration BLOQUEO = Duration.ofMinutes(15);
  private static final String HASH = "$2a$10$hashDePrueba";

  // --- Alta (CU-13a) ---

  @Test
  void crear_correoConMayusculasYEspacios_loGuardaNormalizado() {
    Usuario usuario = Usuario.crear("Ana", "  Ana.Perez@Ciemsa.COM ", HASH, Rol.OPERADOR, null);

    assertThat(usuario.getCorreo()).isEqualTo("ana.perez@ciemsa.com");
  }

  @Test
  void crear_usuarioNuevo_quedaActivoYSinIntentos() {
    Usuario usuario = operador();

    assertThat(usuario.isActivo()).isTrue();
    assertThat(usuario.getIntentosFallidos()).isZero();
    assertThat(usuario.getBloqueadoHasta()).isNull();
  }

  @Test
  void crear_tecnicoSinCuadrilla_lanzaReglaNegocio() {
    assertThatThrownBy(() -> Usuario.crear("Juan", "juan@ciemsa.com", HASH, Rol.TECNICO, null))
        .isInstanceOf(ReglaNegocioException.class)
        .hasMessageContaining("cuadrilla");
  }

  @Test
  void crear_tecnicoConCuadrillaInactiva_lanzaReglaNegocio() {
    Cuadrilla inactiva = Cuadrilla.crear("Cuadrilla Norte", "Norte");
    ReflectionTestUtils.setField(inactiva, "activa", false);

    assertThatThrownBy(() -> Usuario.crear("Juan", "juan@ciemsa.com", HASH, Rol.TECNICO, inactiva))
        .isInstanceOf(ReglaNegocioException.class)
        .hasMessageContaining("inactiva");
  }

  @Test
  void crear_operadorConCuadrilla_ignoraLaCuadrilla() {
    Cuadrilla cuadrilla = Cuadrilla.crear("Cuadrilla Norte", "Norte");

    Usuario usuario = Usuario.crear("Ana", "ana@ciemsa.com", HASH, Rol.OPERADOR, cuadrilla);

    assertThat(usuario.getCuadrilla()).isNull();
  }

  // --- Modificación y baja (CU-13b, CU-13d) ---

  @Test
  void modificar_deTecnicoAOperador_limpiaLaCuadrilla() {
    Cuadrilla cuadrilla = Cuadrilla.crear("Cuadrilla Norte", "Norte");
    Usuario usuario = Usuario.crear("Juan", "juan@ciemsa.com", HASH, Rol.TECNICO, cuadrilla);

    usuario.modificar("Juan", "juan@ciemsa.com", Rol.OPERADOR, null);

    assertThat(usuario.getRol()).isEqualTo(Rol.OPERADOR);
    assertThat(usuario.getCuadrilla()).isNull();
  }

  // --- Cambio de cuadrilla por el técnico (HU-20) ---

  @Test
  void cambiarDeCuadrilla_aOtraActiva_laCambiaYDevuelveTrue() {
    Cuadrilla norte = cuadrilla("Cuadrilla Norte", 1L);
    Cuadrilla sur = cuadrilla("Cuadrilla Sur", 2L);
    Usuario tecnico = Usuario.crear("Juan", "juan@ciemsa.com", HASH, Rol.TECNICO, norte);

    assertThat(tecnico.cambiarDeCuadrilla(sur)).isTrue();
    assertThat(tecnico.getCuadrilla()).isSameAs(sur);
  }

  @Test
  void cambiarDeCuadrilla_aLaMisma_noCambiaNadaYDevuelveFalse() {
    Cuadrilla norte = cuadrilla("Cuadrilla Norte", 1L);
    Usuario tecnico = Usuario.crear("Juan", "juan@ciemsa.com", HASH, Rol.TECNICO, norte);

    // Otra instancia con el mismo id, como la que trae la base.
    assertThat(tecnico.cambiarDeCuadrilla(cuadrilla("Cuadrilla Norte", 1L))).isFalse();
    assertThat(tecnico.getCuadrilla()).isSameAs(norte);
  }

  @Test
  void cambiarDeCuadrilla_aUnaInactiva_lanzaReglaNegocioYNoCambia() {
    Cuadrilla norte = cuadrilla("Cuadrilla Norte", 1L);
    Cuadrilla inactiva = cuadrilla("Cuadrilla Centro", 5L);
    ReflectionTestUtils.setField(inactiva, "activa", false);
    Usuario tecnico = Usuario.crear("Juan", "juan@ciemsa.com", HASH, Rol.TECNICO, norte);

    assertThatThrownBy(() -> tecnico.cambiarDeCuadrilla(inactiva))
        .isInstanceOf(ReglaNegocioException.class)
        .hasMessageContaining("inactiva");
    assertThat(tecnico.getCuadrilla()).isSameAs(norte);
  }

  @Test
  void cambiarDeCuadrilla_noTecnico_lanzaReglaNegocio() {
    Usuario usuario = operador();

    assertThatThrownBy(() -> usuario.cambiarDeCuadrilla(cuadrilla("Cuadrilla Sur", 2L)))
        .isInstanceOf(ReglaNegocioException.class);
    assertThat(usuario.getCuadrilla()).isNull();
  }

  @Test
  void darDeBaja_usuarioActivo_quedaInactivo() {
    Usuario usuario = operador();

    usuario.darDeBaja();

    assertThat(usuario.isActivo()).isFalse();
  }

  @Test
  void reactivar_usuarioDadoDeBaja_quedaActivo() {
    Usuario usuario = operador();
    usuario.darDeBaja();

    usuario.reactivar();

    assertThat(usuario.isActivo()).isTrue();
  }

  @Test
  void reactivar_tecnicoConCuadrillaActiva_quedaActivo() {
    Cuadrilla cuadrilla = Cuadrilla.crear("Cuadrilla Norte", "Norte");
    Usuario tecnico = Usuario.crear("Juan", "juan@ciemsa.com", HASH, Rol.TECNICO, cuadrilla);
    tecnico.darDeBaja();

    tecnico.reactivar();

    assertThat(tecnico.isActivo()).isTrue();
  }

  @Test
  void reactivar_tecnicoConCuadrillaInactiva_lanzaReglaNegocioYSigueInactivo() {
    Cuadrilla cuadrilla = Cuadrilla.crear("Cuadrilla Norte", "Norte");
    Usuario tecnico = Usuario.crear("Juan", "juan@ciemsa.com", HASH, Rol.TECNICO, cuadrilla);
    tecnico.darDeBaja();
    cuadrilla.desactivar(0, 0);

    assertThatThrownBy(tecnico::reactivar)
        .isInstanceOf(ReglaNegocioException.class)
        .hasMessageContaining("Cuadrilla Norte está inactiva");
    assertThat(tecnico.isActivo()).isFalse();
  }

  @Test
  void restablecerContrasena_cuentaBloqueada_cambiaElHashYLaDesbloquea() {
    Usuario usuario = operador();
    fallar(usuario, 5, AHORA);

    usuario.restablecerContrasena("$2a$10$otroHash");

    assertThat(usuario.getPasswordHash()).isEqualTo("$2a$10$otroHash");
    assertThat(usuario.estaBloqueado(AHORA)).isFalse();
  }

  // --- Bloqueo por intentos fallidos (CU-12 4c) ---

  @Test
  void registrarIntentoFallido_cuatroVeces_noBloquea() {
    Usuario usuario = operador();

    fallar(usuario, 4, AHORA);

    assertThat(usuario.getIntentosFallidos()).isEqualTo(4);
    assertThat(usuario.estaBloqueado(AHORA)).isFalse();
  }

  @Test
  void registrarIntentoFallido_quintaVez_bloqueaDuranteLaDuracion() {
    Usuario usuario = operador();

    fallar(usuario, 5, AHORA);

    assertThat(usuario.getBloqueadoHasta()).isEqualTo(AHORA.plus(BLOQUEO));
    assertThat(usuario.estaBloqueado(AHORA.plus(Duration.ofMinutes(14)))).isTrue();
  }

  @Test
  void estaBloqueado_cuandoVenceElBloqueo_devuelveFalse() {
    Usuario usuario = operador();
    fallar(usuario, 5, AHORA);

    assertThat(usuario.estaBloqueado(AHORA.plus(BLOQUEO))).isFalse();
  }

  @Test
  void registrarIntentoFallido_mientrasEstaBloqueado_noExtiendeElBloqueo() {
    Usuario usuario = operador();
    fallar(usuario, 5, AHORA);

    fallar(usuario, 5, AHORA.plus(Duration.ofMinutes(5)));

    assertThat(usuario.getBloqueadoHasta()).isEqualTo(AHORA.plus(BLOQUEO));
    assertThat(usuario.getIntentosFallidos()).isZero();
  }

  @Test
  void registrarIngresoExitoso_conIntentosPrevios_reiniciaElContador() {
    Usuario usuario = operador();
    fallar(usuario, 4, AHORA);

    usuario.registrarIngresoExitoso();
    fallar(usuario, 1, AHORA);

    assertThat(usuario.getIntentosFallidos()).isEqualTo(1);
    assertThat(usuario.estaBloqueado(AHORA)).isFalse();
  }

  private static Usuario operador() {
    return Usuario.crear("Ana", "ana@ciemsa.com", HASH, Rol.OPERADOR, null);
  }

  /** Con id, como una cuadrilla guardada. */
  private static Cuadrilla cuadrilla(String nombre, Long id) {
    Cuadrilla cuadrilla = Cuadrilla.crear(nombre, null);
    ReflectionTestUtils.setField(cuadrilla, "id", id);
    return cuadrilla;
  }

  private static void fallar(Usuario usuario, int veces, Instant cuando) {
    for (int i = 0; i < veces; i++) {
      usuario.registrarIntentoFallido(cuando, BLOQUEO);
    }
  }
}
