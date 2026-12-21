package com.ciemsa.sigma.ot.domain;

import com.ciemsa.sigma.shared.domain.BaseEntity;
import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Un cambio de fecha de una OT asignada, con su motivo y quién lo hizo. La maneja la OT. */
@Entity
@Table(name = "reprogramacion")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Reprogramacion extends BaseEntity {

  public static final int LARGO_MAXIMO_DETALLE = 500;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id_reprogramacion")
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "id_orden_trabajo")
  @Getter(AccessLevel.NONE)
  private OrdenTrabajo ordenTrabajo;

  @Column(name = "fecha_anterior", nullable = false)
  private LocalDate fechaAnterior;

  @Column(name = "fecha_nueva", nullable = false)
  private LocalDate fechaNueva;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private MotivoReprogramacion motivo;

  @Column(length = LARGO_MAXIMO_DETALLE)
  private String detalle;

  /** Del módulo administracion: se referencia por id. */
  @Column(name = "id_usuario", nullable = false)
  private Long idUsuario;

  /** Solo la OT registra reprogramaciones. El detalle es obligatorio con OTRO. */
  static Reprogramacion registrar(
      OrdenTrabajo ordenTrabajo,
      LocalDate fechaAnterior,
      LocalDate fechaNueva,
      MotivoReprogramacion motivo,
      String detalle,
      Long idUsuario) {
    if (motivo == null) {
      throw new ReglaNegocioException("Indicá el motivo de la reprogramación.");
    }
    String detalleLimpio = detalle == null || detalle.isBlank() ? null : detalle.strip();
    if (motivo.requiereDetalle() && detalleLimpio == null) {
      throw new ReglaNegocioException("Detallá el motivo de la reprogramación.");
    }
    if (detalleLimpio != null && detalleLimpio.length() > LARGO_MAXIMO_DETALLE) {
      throw new ReglaNegocioException(
          "El detalle admite hasta " + LARGO_MAXIMO_DETALLE + " caracteres.");
    }
    Reprogramacion reprogramacion = new Reprogramacion();
    reprogramacion.ordenTrabajo = Objects.requireNonNull(ordenTrabajo);
    reprogramacion.fechaAnterior = Objects.requireNonNull(fechaAnterior);
    reprogramacion.fechaNueva = Objects.requireNonNull(fechaNueva);
    reprogramacion.motivo = motivo;
    reprogramacion.detalle = detalleLimpio;
    reprogramacion.idUsuario = Objects.requireNonNull(idUsuario);
    return reprogramacion;
  }
}
