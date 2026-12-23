package com.ciemsa.sigma.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.administracion.Usuario;
import com.ciemsa.sigma.administracion.UsuarioRepository;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.MotivoDescarte;
import com.ciemsa.sigma.reclamos.domain.PropuestaIa;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import com.ciemsa.sigma.reclamos.domain.ReclamoConvertido;
import com.ciemsa.sigma.reclamos.domain.ReclamoDescartado;
import com.ciemsa.sigma.reclamos.domain.ReclamoRecibido;
import com.ciemsa.sigma.reclamos.infrastructure.ReclamoRepository;
import com.ciemsa.sigma.shared.seguridad.Rol;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Los eventos del reclamo dejan su registro en la bitácora (#182), con propuesta y decisión. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class BitacoraReclamoTest {

  private static final Instant AHORA = Instant.parse("2026-12-19T13:00:00Z");

  @Autowired private ApplicationEventPublisher eventos;
  @Autowired private ReclamoRepository reclamoRepository;
  @Autowired private UsuarioRepository usuarioRepository;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void recibido_quedaSinUsuarioYConElCanal() {
    Long id = nuevoReclamo("bit-1");

    eventos.publishEvent(new ReclamoRecibido(id, CanalReclamo.TELEGRAM, AHORA));

    Map<String, Object> fila = registro(id, "RECEPCION");
    assertThat(fila.get("id_usuario")).isNull();
    assertThat(fila.get("nombre_usuario")).isEqualTo("Canal TELEGRAM");
    assertThat(fila.get("canal")).isEqualTo("TELEGRAM");
    assertThat(fila.get("estado")).isEqualTo("POR_REVISAR");
  }

  @Test
  void convertido_guardaPropuestaYDecision() {
    Long id = nuevoReclamo("bit-2");
    Long operador = operador("op-convierte@reclamos.ciemsa.com");

    eventos.publishEvent(
        new ReclamoConvertido(id, 99L, new PropuestaIa(5L, 10L, true), 6L, 10L, operador, AHORA));

    Map<String, Object> fila = registro(id, "CONVERSION");
    assertThat(fila.get("id_usuario")).isEqualTo(operador);
    assertThat(fila.get("propuesta_categoria")).isEqualTo("5");
    assertThat(fila.get("decision_categoria")).isEqualTo("6");
  }

  @Test
  void descartado_guardaElMotivo() {
    Long id = nuevoReclamo("bit-3");
    Long operador = operador("op-descarta@reclamos.ciemsa.com");

    eventos.publishEvent(
        new ReclamoDescartado(
            id, MotivoDescarte.BROMA, null, new PropuestaIa(null, null, false), operador, AHORA));

    Map<String, Object> fila = registro(id, "DESCARTE");
    assertThat(fila.get("motivo")).isEqualTo("BROMA");
  }

  private Long nuevoReclamo(String idChat) {
    return reclamoRepository
        .saveAndFlush(Reclamo.iniciar(CanalReclamo.TELEGRAM, idChat, AHORA))
        .getId();
  }

  private Long operador(String correo) {
    return usuarioRepository
        .save(Usuario.crear("Operador Reclamos", correo, "$2a$10$hash", Rol.OPERADOR, null))
        .getId();
  }

  /** La fila de esa acción, con los valores del JSON que interesan ya extraídos como texto. */
  private Map<String, Object> registro(Long idReclamo, String accion) {
    return jdbc.queryForMap(
        "SELECT id_usuario, nombre_usuario,"
            + " valor_nuevo::jsonb ->> 'canal' AS canal,"
            + " valor_nuevo::jsonb ->> 'estado' AS estado,"
            + " valor_nuevo::jsonb #>> '{propuesta,idCategoriaFalla}' AS propuesta_categoria,"
            + " valor_nuevo::jsonb #>> '{decision,idCategoriaFalla}' AS decision_categoria,"
            + " valor_nuevo::jsonb #>> '{decision,motivo}' AS motivo"
            + " FROM registro_auditoria WHERE entidad = 'RECLAMO' AND id_entidad = ? AND accion = ?",
        idReclamo,
        accion);
  }
}
