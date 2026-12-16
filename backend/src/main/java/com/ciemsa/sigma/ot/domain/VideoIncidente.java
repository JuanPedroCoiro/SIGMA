package com.ciemsa.sigma.ot.domain;

import com.ciemsa.sigma.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * El video de un incidente (#119): uno como máximo (uq_video_incidente_id_incidente). Como los
 * adjuntos, el contenido está en AlmacenArchivos; acá, sus datos y dónde encontrarlo.
 */
@Entity
@Table(name = "video_incidente")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VideoIncidente extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id_video_incidente")
  private Long id;

  @Column(name = "id_incidente", nullable = false)
  private Long idIncidente;

  /** Solo para mostrar: el archivo se guarda con otro nombre. */
  @Column(name = "nombre_original", nullable = false, length = NombreArchivo.LARGO_MAXIMO)
  private String nombreOriginal;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private TipoVideo tipo;

  @Column(name = "tamanio_bytes", nullable = false)
  private long tamanioBytes;

  @Column(nullable = false, length = 255)
  private String ubicacion;

  /** Quién lo subió. */
  @Column(name = "id_usuario", nullable = false)
  private Long idUsuario;

  public static VideoIncidente nuevo(
      Long idIncidente,
      String nombreOriginal,
      TipoVideo tipo,
      long tamanioBytes,
      String ubicacion,
      Long idUsuario) {
    VideoIncidente video = new VideoIncidente();
    video.idIncidente = Objects.requireNonNull(idIncidente);
    video.nombreOriginal = NombreArchivo.limpiar(nombreOriginal, "video");
    video.tipo = Objects.requireNonNull(tipo);
    video.tamanioBytes = tamanioBytes;
    video.ubicacion = Objects.requireNonNull(ubicacion);
    video.idUsuario = Objects.requireNonNull(idUsuario);
    return video;
  }
}
