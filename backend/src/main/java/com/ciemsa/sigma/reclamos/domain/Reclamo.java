package com.ciemsa.sigma.reclamos.domain;

import com.ciemsa.sigma.shared.domain.BaseEntity;
import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;

/**
 * Reclamo recibido por un canal de mensajería (RF-31, CU-23). Nace En conversación con el primer
 * mensaje; las transiciones las decide {@link EstadoReclamo}. La instalación, la categoría y el
 * incidente son de otros módulos: se referencian por id.
 */
@Entity
@Table(name = "reclamo")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Reclamo extends BaseEntity {

  /** Sin respuesta durante este tiempo, la conversación se abandona (CU-23 *a). */
  public static final Duration INACTIVIDAD_MAXIMA = Duration.ofMinutes(30);

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id_reclamo")
  private Long id;

  /** REC-nnnn: lo asigna la base con una secuencia. */
  @Generated
  @Column(insertable = false, updatable = false, length = 20)
  private String numero;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private CanalReclamo canal;

  /** Id del chat en el canal. Dato personal: no se envía al modelo de IA (R16). */
  @Column(name = "id_chat", nullable = false, length = 100)
  private String idChat;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private EstadoReclamo estado;

  @Column(name = "id_instalacion")
  private Long idInstalacion;

  @Column(precision = 9, scale = 6)
  private BigDecimal latitud;

  @Column(precision = 9, scale = 6)
  private BigDecimal longitud;

  /** Cuando la persona no sabe la instalación ni puede mandar la ubicación (CU-23 3a). */
  @Column(length = 300)
  private String direccion;

  @Column(length = 2000)
  private String descripcion;

  /** Propuesta de la IA (RF-32, #185): se muestra como sugerencia, nunca se aplica sola. */
  @Column(name = "id_categoria_falla_propuesta")
  private Long idCategoriaFallaPropuesta;

  @Column(name = "id_instalacion_propuesta")
  private Long idInstalacionPropuesta;

  @Column(name = "foto_es_semaforo")
  private Boolean fotoEsSemaforo;

  /** El incidente que generó al convertirse (CU-23 paso 12). */
  @Column(name = "id_incidente")
  private Long idIncidente;

  @Enumerated(EnumType.STRING)
  @Column(name = "motivo_descarte", length = 20)
  private MotivoDescarte motivoDescarte;

  @Column(name = "detalle_descarte", length = 500)
  private String detalleDescarte;

  /** El Operador que lo convirtió o lo descartó. */
  @Column(name = "id_usuario_decision")
  private Long idUsuarioDecision;

  @Column(name = "decidido_en")
  private Instant decididoEn;

  @Column(name = "ultimo_mensaje_en", nullable = false)
  private Instant ultimoMensajeEn;

  /** Cuándo pasó a Por revisar: ordena la bandeja del más viejo al más nuevo (#186). */
  @Column(name = "confirmado_en")
  private Instant confirmadoEn;

  /** El primer mensaje de la persona abre el reclamo (CU-23 pasos 1 y 2). */
  public static Reclamo iniciar(CanalReclamo canal, String idChat, Instant ahora) {
    Reclamo reclamo = new Reclamo();
    reclamo.canal = Objects.requireNonNull(canal);
    reclamo.idChat = Objects.requireNonNull(idChat);
    reclamo.estado = EstadoReclamo.EN_CONVERSACION;
    reclamo.ultimoMensajeEn = Objects.requireNonNull(ahora);
    return reclamo;
  }

  // --- Operaciones: cada una delega en el estado ---

  /** La persona confirma el resumen (CU-23 paso 8): pasa a la bandeja del Operador. */
  public void confirmar(Instant ahora) {
    estado.confirmar(this, ahora);
  }

  public void abandonar(Instant ahora) {
    estado.abandonar(this, ahora);
  }

  public void convertir(Long idIncidente, Long idUsuario, Instant ahora) {
    estado.convertir(this, idIncidente, idUsuario, ahora);
  }

  public void descartar(MotivoDescarte motivo, String detalle, Long idUsuario, Instant ahora) {
    estado.descartar(this, motivo, detalle, idUsuario, ahora);
  }

  /**
   * Sigue En conversación y pasó el tiempo máximo sin mensajes: la tarea programada lo abandona.
   */
  public boolean debeAbandonarse(Instant ahora) {
    return estado == EstadoReclamo.EN_CONVERSACION
        && !ultimoMensajeEn.plus(INACTIVIDAD_MAXIMA).isAfter(ahora);
  }

  // --- Solo para EstadoReclamo (de paquete): registran los datos de cada transición ---

  void registrarConfirmacion(Instant ahora) {
    if (descripcion == null || descripcion.isBlank()) {
      throw new ReglaNegocioException("Falta qué pasó para confirmar el reclamo.");
    }
    if (idInstalacion == null && latitud == null && (direccion == null || direccion.isBlank())) {
      throw new ReglaNegocioException("Falta la instalación, la ubicación o la dirección.");
    }
    this.confirmadoEn = Objects.requireNonNull(ahora);
  }

  void registrarConversion(Long idIncidente, Long idUsuario, Instant ahora) {
    this.idIncidente = Objects.requireNonNull(idIncidente);
    registrarDecision(idUsuario, ahora);
  }

  void registrarDescarte(MotivoDescarte motivo, String detalle, Long idUsuario, Instant ahora) {
    String limpio = detalle == null || detalle.isBlank() ? null : detalle.strip();
    if (motivo == MotivoDescarte.OTRO && limpio == null) {
      throw new ReglaNegocioException("Indicá el motivo del descarte.");
    }
    if (limpio != null && limpio.length() > 500) {
      throw new ReglaNegocioException("El detalle del descarte no puede pasar de 500 caracteres.");
    }
    this.motivoDescarte = Objects.requireNonNull(motivo);
    this.detalleDescarte = limpio;
    registrarDecision(idUsuario, ahora);
  }

  void cambiarEstado(EstadoReclamo nuevo) {
    this.estado = nuevo;
  }

  private void registrarDecision(Long idUsuario, Instant ahora) {
    this.idUsuarioDecision = Objects.requireNonNull(idUsuario);
    this.decididoEn = Objects.requireNonNull(ahora);
  }
}
