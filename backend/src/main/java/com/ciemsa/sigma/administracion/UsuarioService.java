package com.ciemsa.sigma.administracion;

import com.ciemsa.sigma.administracion.dto.CrearUsuarioRequest;
import com.ciemsa.sigma.administracion.dto.DesactivacionResponse;
import com.ciemsa.sigma.administracion.dto.ModificarUsuarioRequest;
import com.ciemsa.sigma.administracion.dto.RestablecerContrasenaRequest;
import com.ciemsa.sigma.administracion.dto.UsuarioResponse;
import com.ciemsa.sigma.administracion.eventos.DatosUsuario;
import com.ciemsa.sigma.administracion.eventos.EventosUsuario.ContrasenaRestablecida;
import com.ciemsa.sigma.administracion.eventos.EventosUsuario.UsuarioActivado;
import com.ciemsa.sigma.administracion.eventos.EventosUsuario.UsuarioCreado;
import com.ciemsa.sigma.administracion.eventos.EventosUsuario.UsuarioDesactivado;
import com.ciemsa.sigma.administracion.eventos.EventosUsuario.UsuarioModificado;
import com.ciemsa.sigma.ot.application.OrdenTrabajoConsultaService;
import com.ciemsa.sigma.shared.domain.ConflictoException;
import com.ciemsa.sigma.shared.domain.NoEncontradoException;
import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import com.ciemsa.sigma.shared.seguridad.CuadrillaDelUsuario;
import com.ciemsa.sigma.shared.seguridad.Rol;
import com.ciemsa.sigma.shared.seguridad.UsuarioActual;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Gestión de usuarios por la Jefatura (CU-13). */
@Service
@RequiredArgsConstructor
@Transactional
public class UsuarioService implements CuadrillaDelUsuario {

  private final UsuarioRepository usuarioRepository;
  private final CuadrillaRepository cuadrillaRepository;
  private final PasswordEncoder passwordEncoder;
  private final UsuarioActual usuarioActual;
  private final OrdenTrabajoConsultaService ordenTrabajoConsultaService;
  private final Clock clock;
  private final ApplicationEventPublisher eventos;

  /** CU-13a: alta con contraseña inicial. */
  public UsuarioResponse crear(CrearUsuarioRequest req) {
    String correo = Usuario.normalizarCorreo(req.correo());
    if (usuarioRepository.existsByCorreo(correo)) {
      throw correoEnUso(correo); // 4a
    }
    Usuario usuario =
        Usuario.crear(
            req.nombre(),
            correo,
            passwordEncoder.encode(req.password()),
            req.rol(),
            buscarCuadrilla(req.rol(), req.idCuadrilla())); // 4b lo valida la entidad
    guardar(usuario);
    eventos.publishEvent(
        new UsuarioCreado(usuario.getId(), DatosUsuario.de(usuario), usuarioActual.id(), ahora()));
    return UsuarioResponse.de(usuario);
  }

  /** CU-13b: datos personales, rol o cuadrilla. El rol nuevo rige desde el siguiente ingreso. */
  public UsuarioResponse modificar(Long id, ModificarUsuarioRequest req) {
    Usuario usuario = buscar(id);
    String correo = Usuario.normalizarCorreo(req.correo());
    if (usuarioRepository.existsByCorreoAndIdNot(correo, id)) {
      throw correoEnUso(correo); // 3a
    }
    if (req.rol() != Rol.JEFATURA) {
      verificarQueQuedeOtraJefatura(usuario);
    }
    DatosUsuario anterior = DatosUsuario.de(usuario);
    usuario.modificar(
        req.nombre(), correo, req.rol(), buscarCuadrilla(req.rol(), req.idCuadrilla()));
    guardar(usuario);
    eventos.publishEvent(
        new UsuarioModificado(id, anterior, DatosUsuario.de(usuario), usuarioActual.id(), ahora()));
    return UsuarioResponse.de(usuario);
  }

  /** CU-13b: la Jefatura asigna una contraseña nueva; también levanta un bloqueo vigente. */
  public void restablecerContrasena(Long id, RestablecerContrasenaRequest req) {
    buscar(id).restablecerContrasena(passwordEncoder.encode(req.password()));
    eventos.publishEvent(new ContrasenaRestablecida(id, usuarioActual.id(), ahora()));
  }

  /** Nombre del usuario, para dejarlo como foto en la bitácora. */
  @Transactional(readOnly = true)
  public Optional<String> nombreDe(Long idUsuario) {
    return usuarioRepository.findById(idUsuario).map(Usuario::getNombre);
  }

  /** CU-13c: listado paginado, con filtros opcionales por rol y por estado. */
  @Transactional(readOnly = true)
  public Page<UsuarioResponse> listar(Rol rol, Boolean activo, Pageable pageable) {
    Specification<Usuario> filtro = Specification.unrestricted();
    if (rol != null) {
      filtro = filtro.and((usuario, query, cb) -> cb.equal(usuario.get("rol"), rol));
    }
    if (activo != null) {
      filtro = filtro.and((usuario, query, cb) -> cb.equal(usuario.get("activo"), activo));
    }
    return usuarioRepository.findAll(filtro, pageable).map(UsuarioResponse::de);
  }

  /** CU-13c: detalle. */
  @Transactional(readOnly = true)
  public UsuarioResponse obtener(Long id) {
    return UsuarioResponse.de(buscar(id));
  }

  /**
   * La cuadrilla actual del usuario, leída de la base y no de la sesión (el técnico puede cambiar
   * de cuadrilla con la sesión abierta). Vacío si no existe o no tiene cuadrilla.
   */
  @Override
  @Transactional(readOnly = true)
  public Optional<Long> idCuadrillaDe(Long idUsuario) {
    return usuarioRepository.findById(idUsuario).map(Usuario::getCuadrilla).map(Cuadrilla::getId);
  }

  /**
   * CU-13d: baja lógica; la cuenta no puede ingresar pero conserva su historial. Si es un técnico,
   * la respuesta avisa cuántas OTs tiene su cuadrilla entre manos (3a): la baja no se impide.
   */
  public DesactivacionResponse desactivar(Long id) {
    if (id.equals(usuarioActual.id())) {
      throw new ReglaNegocioException("No podés desactivar tu propia cuenta.");
    }
    Usuario usuario = buscar(id);
    verificarQueQuedeOtraJefatura(usuario);
    boolean estabaActivo = usuario.isActivo();
    usuario.darDeBaja();
    if (estabaActivo) { // si ya estaba inactiva no cambió nada: no va a la bitácora
      eventos.publishEvent(new UsuarioDesactivado(id, usuarioActual.id(), ahora()));
    }
    return avisoDesactivacion(usuario);
  }

  /** Vuelve a habilitar una cuenta desactivada. */
  public void activar(Long id) {
    Usuario usuario = buscar(id);
    boolean estabaActivo = usuario.isActivo();
    usuario.reactivar();
    if (!estabaActivo) { // si ya estaba activa no cambió nada: no va a la bitácora
      eventos.publishEvent(new UsuarioActivado(id, usuarioActual.id(), ahora()));
    }
  }

  private Instant ahora() {
    return Instant.now(clock);
  }

  private Usuario buscar(Long id) {
    return usuarioRepository
        .findById(id)
        .orElseThrow(() -> new NoEncontradoException("No existe el usuario " + id + "."));
  }

  /** Solo los técnicos llevan cuadrilla; para los demás roles se ignora. */
  private Cuadrilla buscarCuadrilla(Rol rol, Long idCuadrilla) {
    if (!rol.requiereCuadrilla() || idCuadrilla == null) {
      return null;
    }
    return cuadrillaRepository
        .findById(idCuadrilla)
        .orElseThrow(() -> new ReglaNegocioException("La cuadrilla elegida no existe."));
  }

  /** Sin ninguna Jefatura activa, nadie podría volver a gestionar usuarios. */
  private void verificarQueQuedeOtraJefatura(Usuario usuario) {
    if (usuario.getRol() == Rol.JEFATURA
        && usuario.isActivo()
        && usuarioRepository.countByRolAndActivoTrue(Rol.JEFATURA) <= 1) {
      throw new ReglaNegocioException("Tiene que quedar al menos una Jefatura activa.");
    }
  }

  /**
   * El conteo de técnicos ya no incluye al que se desactivó: antes de la consulta, Hibernate hace
   * flush de su baja (modo AUTO).
   */
  private DesactivacionResponse avisoDesactivacion(Usuario usuario) {
    Cuadrilla cuadrilla = usuario.getCuadrilla();
    if (usuario.getRol() != Rol.TECNICO || cuadrilla == null) {
      return DesactivacionResponse.sinAviso();
    }
    return new DesactivacionResponse(
        cuadrilla.getNombre(),
        ordenTrabajoConsultaService.contarAbiertasDeCuadrilla(cuadrilla.getId()),
        usuarioRepository.countByCuadrillaIdAndRolAndActivoTrue(cuadrilla.getId(), Rol.TECNICO));
  }

  /**
   * Guarda y fuerza el SQL acá, para traducir el choque con uq_usuario_correo si dos altas con el
   * mismo correo llegan a la vez y las dos pasan el exists previo.
   */
  private void guardar(Usuario usuario) {
    try {
      usuarioRepository.saveAndFlush(usuario);
    } catch (DataIntegrityViolationException ex) {
      throw correoEnUso(usuario.getCorreo());
    }
  }

  private static ConflictoException correoEnUso(String correo) {
    return new ConflictoException(
        "correo-duplicado", "Ya existe un usuario con el correo " + correo + ".");
  }
}
