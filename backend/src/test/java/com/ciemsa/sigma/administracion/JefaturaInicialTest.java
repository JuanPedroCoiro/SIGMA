package com.ciemsa.sigma.administracion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ciemsa.sigma.shared.seguridad.Rol;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

/** La primera Jefatura del servidor (#96), creada desde las variables de entorno. */
@ExtendWith(MockitoExtension.class)
class JefaturaInicialTest {

  private static final String HASH = "$2a$10$hashDePrueba";
  private static final String CONTRASENA = "UnaClaveDePrueba1";

  @Mock private UsuarioRepository usuarioRepository;
  @Mock private PasswordEncoder passwordEncoder;

  private JefaturaInicial con(String correo, String contrasena) {
    return new JefaturaInicial(usuarioRepository, passwordEncoder, correo, contrasena);
  }

  @Test
  void sinVariables_noHaceNada() {
    assertThat(con("", "").crearSiFalta()).isFalse();
    assertThat(con("jefa@sigma.test", "  ").crearSiFalta()).isFalse();

    verifyNoInteractions(usuarioRepository, passwordEncoder);
  }

  @Test
  void conUnaJefaturaActiva_noCreaOtra() {
    when(usuarioRepository.countByRolAndActivoTrue(Rol.JEFATURA)).thenReturn(1L);

    assertThat(con("jefa@sigma.test", CONTRASENA).crearSiFalta()).isFalse();

    verify(usuarioRepository, never()).save(any());
  }

  @Test
  void contrasenaCorta_frenaElArranque() {
    when(usuarioRepository.countByRolAndActivoTrue(Rol.JEFATURA)).thenReturn(0L);

    assertThatThrownBy(() -> con("jefa@sigma.test", "corta").crearSiFalta())
        .isInstanceOf(IllegalStateException.class)
        .hasMessageContaining("entre 10 y 72");

    verify(usuarioRepository, never()).save(any());
  }

  @Test
  void correoYaUsado_noLaCrea() {
    when(usuarioRepository.countByRolAndActivoTrue(Rol.JEFATURA)).thenReturn(0L);
    when(usuarioRepository.existsByCorreo("jefa@sigma.test")).thenReturn(true);

    assertThat(con("Jefa@Sigma.test", CONTRASENA).crearSiFalta()).isFalse();

    verify(usuarioRepository, never()).save(any());
  }

  @Test
  void sinJefatura_laCreaConLaContrasenaHasheadaYElCorreoEnMinusculas() {
    when(usuarioRepository.countByRolAndActivoTrue(Rol.JEFATURA)).thenReturn(0L);
    when(passwordEncoder.encode(CONTRASENA)).thenReturn(HASH);

    assertThat(con("  Jefa@Sigma.TEST ", CONTRASENA).crearSiFalta()).isTrue();

    ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
    verify(usuarioRepository).save(guardado.capture());
    Usuario jefatura = guardado.getValue();
    assertThat(jefatura.getCorreo()).isEqualTo("jefa@sigma.test");
    assertThat(jefatura.getRol()).isEqualTo(Rol.JEFATURA);
    assertThat(jefatura.getPasswordHash()).isEqualTo(HASH);
    assertThat(jefatura.isActivo()).isTrue();
  }

  @Test
  void nuncaGuardaLaContrasenaEnTextoPlano() {
    when(usuarioRepository.countByRolAndActivoTrue(Rol.JEFATURA)).thenReturn(0L);
    when(passwordEncoder.encode(CONTRASENA)).thenReturn(HASH);

    con("jefa@sigma.test", CONTRASENA).crearSiFalta();

    ArgumentCaptor<Usuario> guardado = ArgumentCaptor.forClass(Usuario.class);
    verify(usuarioRepository).save(guardado.capture());
    assertThat(guardado.getValue().getPasswordHash()).doesNotContain(CONTRASENA);
  }
}
