package com.ciemsa.sigma.administracion;

import com.ciemsa.sigma.shared.seguridad.Rol;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * La primera cuenta del servidor (#96): con la base recién creada no hay nadie para iniciar sesión,
 * y los usuarios de db/datos-dev tienen una contraseña publicada. Si no hay ninguna Jefatura activa
 * y vienen SIGMA_JEFATURA_CORREO y SIGMA_JEFATURA_CONTRASENA (del panel de la nube, nunca del
 * repo), la crea al arrancar; la Jefatura da de alta al resto (CU-13a). Con alguna Jefatura activa,
 * o sin las variables, no hace nada: reiniciar no crea otra.
 */
@Slf4j
@Component
public class JefaturaInicial implements ApplicationRunner {

  /** Las mismas reglas que el alta (CrearUsuarioRequest). */
  static final int LARGO_MINIMO_CONTRASENA = 10;

  static final int LARGO_MAXIMO_CONTRASENA = 72;

  private final UsuarioRepository usuarioRepository;
  private final PasswordEncoder passwordEncoder;
  private final String correo;
  private final String contrasena;

  public JefaturaInicial(
      UsuarioRepository usuarioRepository,
      PasswordEncoder passwordEncoder,
      @Value("${sigma.jefatura-inicial.correo:}") String correo,
      @Value("${sigma.jefatura-inicial.contrasena:}") String contrasena) {
    this.usuarioRepository = usuarioRepository;
    this.passwordEncoder = passwordEncoder;
    this.correo = correo;
    this.contrasena = contrasena;
  }

  @Override
  public void run(ApplicationArguments args) {
    crearSiFalta();
  }

  /**
   * True si la creó. Una contraseña fuera de las reglas frena el arranque: es un error de config.
   */
  boolean crearSiFalta() {
    if (correo.isBlank() || contrasena.isBlank()) {
      return false;
    }
    if (usuarioRepository.countByRolAndActivoTrue(Rol.JEFATURA) > 0) {
      return false;
    }
    if (contrasena.length() < LARGO_MINIMO_CONTRASENA
        || contrasena.length() > LARGO_MAXIMO_CONTRASENA) {
      throw new IllegalStateException(
          "SIGMA_JEFATURA_CONTRASENA debe tener entre 10 y 72 caracteres.");
    }
    if (usuarioRepository.existsByCorreo(Usuario.normalizarCorreo(correo))) {
      log.warn("No se creó la Jefatura inicial: ya existe un usuario con ese correo.");
      return false;
    }
    usuarioRepository.save(
        Usuario.crear("Jefatura", correo, passwordEncoder.encode(contrasena), Rol.JEFATURA, null));
    log.info("Se creó la Jefatura inicial.");
    return true;
  }
}
