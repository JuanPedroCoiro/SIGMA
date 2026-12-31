package com.ciemsa.sigma.reclamos.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ciemsa.sigma.TestcontainersConfiguration;
import com.ciemsa.sigma.reclamos.domain.AutorMensaje;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.EstadoReclamo;
import com.ciemsa.sigma.reclamos.domain.FotoReclamo;
import com.ciemsa.sigma.reclamos.domain.MensajeReclamo;
import com.ciemsa.sigma.reclamos.domain.PasoConversacion;
import com.ciemsa.sigma.reclamos.domain.Reclamo;
import com.ciemsa.sigma.reclamos.domain.TipoMensaje;
import com.ciemsa.sigma.shared.archivos.TipoImagen;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Reclamo, mensajes y fotos contra PostgreSQL: mapeo, numeración y restricciones de V20. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@Transactional
class ReclamoRepositoryTest {

  private static final Instant AHORA = Instant.parse("2026-12-19T13:00:00Z");

  @Autowired private ReclamoRepository reclamoRepository;
  @Autowired private MensajeReclamoRepository mensajeRepository;
  @Autowired private FotoReclamoRepository fotoRepository;
  @Autowired private EntityManager entityManager;
  @Autowired private JdbcTemplate jdbc;

  @Test
  void save_reclamo_asignaNumeroRecYVersion() {
    Long id =
        reclamoRepository
            .saveAndFlush(Reclamo.iniciar(CanalReclamo.TELEGRAM, "chat-1", AHORA))
            .getId();
    entityManager.clear();

    Reclamo leido = reclamoRepository.findById(id).orElseThrow();
    assertThat(leido.getNumero()).matches("REC-\\d{4,}");
    assertThat(leido.getEstado()).isEqualTo(EstadoReclamo.EN_CONVERSACION);
    assertThat(leido.getCanal()).isEqualTo(CanalReclamo.TELEGRAM);
    assertThat(leido.getVersion()).isZero();
  }

  @Test
  void save_dosConversacionesAbiertasDelMismoChat_rechaza() {
    reclamoRepository.saveAndFlush(Reclamo.iniciar(CanalReclamo.TELEGRAM, "chat-2", AHORA));

    assertThatThrownBy(
            () ->
                reclamoRepository.saveAndFlush(
                    Reclamo.iniciar(CanalReclamo.TELEGRAM, "chat-2", AHORA)))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void save_mismoChatConLaAnteriorAbandonada_permite() {
    Reclamo anterior = Reclamo.iniciar(CanalReclamo.TELEGRAM, "chat-3", AHORA);
    anterior.abandonar(AHORA);
    reclamoRepository.saveAndFlush(anterior);

    Reclamo nuevo =
        reclamoRepository.saveAndFlush(Reclamo.iniciar(CanalReclamo.TELEGRAM, "chat-3", AHORA));

    assertThat(nuevo.getId()).isNotNull();
  }

  @Test
  void findByEstadoAndUltimoMensajeEn_soloLosInactivos() {
    Reclamo viejo =
        reclamoRepository.save(
            Reclamo.iniciar(CanalReclamo.SIMULADO, "viejo", AHORA.minusSeconds(31 * 60)));
    reclamoRepository.save(Reclamo.iniciar(CanalReclamo.SIMULADO, "nuevo", AHORA));

    List<Reclamo> inactivos =
        reclamoRepository.findByEstadoAndUltimoMensajeEnLessThanEqual(
            EstadoReclamo.EN_CONVERSACION, AHORA.minus(Reclamo.INACTIVIDAD_MAXIMA));

    assertThat(inactivos).extracting(Reclamo::getId).containsExactly(viejo.getId());
  }

  @Test
  void save_mensajesYFotos_seLeenEnOrden() {
    Long idReclamo =
        reclamoRepository.save(Reclamo.iniciar(CanalReclamo.TELEGRAM, "chat-4", AHORA)).getId();
    mensajeRepository.save(
        MensajeReclamo.nuevo(idReclamo, AutorMensaje.PERSONA, TipoMensaje.TEXTO, "Hola", AHORA));
    mensajeRepository.save(
        MensajeReclamo.nuevo(
            idReclamo,
            AutorMensaje.SISTEMA,
            TipoMensaje.TEXTO,
            "¿Qué instalación?",
            AHORA.plusSeconds(1)));
    fotoRepository.save(FotoReclamo.nueva(idReclamo, TipoImagen.JPEG, 1024, "reclamos/a.jpg"));
    entityManager.flush();
    entityManager.clear();

    assertThat(mensajeRepository.findByIdReclamoOrderByEnviadoEnAscIdAsc(idReclamo))
        .extracting(MensajeReclamo::getAutor)
        .containsExactly(AutorMensaje.PERSONA, AutorMensaje.SISTEMA);
    assertThat(fotoRepository.countByIdReclamo(idReclamo)).isEqualTo(1);
  }

  @Test
  void save_conversacion_guardaElPasoYElTurno() {
    Reclamo reclamo = Reclamo.iniciar(CanalReclamo.TELEGRAM, "chat-6", AHORA);
    reclamo.preguntarPorBusqueda(PasoConversacion.ELEGIR_INSTALACION, "ruta 5");
    Long id = reclamoRepository.saveAndFlush(reclamo).getId();
    entityManager.clear();

    Reclamo leido = reclamoRepository.findById(id).orElseThrow();
    assertThat(leido.getPaso()).isEqualTo(PasoConversacion.ELEGIR_INSTALACION);
    assertThat(leido.getTurno()).isEqualTo(1);
    assertThat(leido.getTextoBusqueda()).isEqualTo("ruta 5");
    assertThat(leido.isFotosCerradas()).isFalse();
  }

  /** El CHECK de V23 admite todos los pasos del enum. */
  @ParameterizedTest
  @EnumSource(PasoConversacion.class)
  void save_cadaPaso_loAdmiteLaBase(PasoConversacion paso) {
    Reclamo reclamo = Reclamo.iniciar(CanalReclamo.TELEGRAM, "chat-7", AHORA);
    reclamo.preguntar(paso);

    assertThat(reclamoRepository.saveAndFlush(reclamo).getId()).isNotNull();
  }

  @Test
  void checkConvertido_sinIncidente_rechaza() {
    Long id =
        reclamoRepository
            .saveAndFlush(Reclamo.iniciar(CanalReclamo.TELEGRAM, "chat-5", AHORA))
            .getId();

    assertThatThrownBy(
            () ->
                jdbc.update(
                    "UPDATE reclamo SET estado = 'CONVERTIDO', confirmado_en = now(),"
                        + " id_usuario_decision = NULL WHERE id_reclamo = ?",
                    id))
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void bitacora_recepcionSinUsuario_permitida_yOtraAccionSinUsuario_no() {
    String insert =
        "INSERT INTO registro_auditoria (entidad, id_entidad, accion, id_usuario,"
            + " nombre_usuario, fecha_hora) VALUES ('RECLAMO', 1, ?, NULL, 'Telegram (ciudadano)',"
            + " now())";

    assertThat(jdbc.update(insert, "RECEPCION")).isEqualTo(1);
    assertThatThrownBy(() -> jdbc.update(insert, "DESCARTE"))
        .isInstanceOf(DataIntegrityViolationException.class);
  }
}
