package com.ciemsa.sigma.reclamos.domain;

import com.ciemsa.sigma.shared.archivos.TipoImagen;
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
 * Foto que mandó la persona en la conversación (CU-23 paso 6), hasta tres por reclamo. Va al mismo
 * almacenamiento que las del incidente: acá se guarda su ubicación en {@code AlmacenArchivos},
 * nunca el contenido. Al convertir el reclamo, pasan al incidente (#187).
 */
@Entity
@Table(name = "foto_reclamo")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FotoReclamo extends BaseEntity {

  /** Igual que en el incidente (CU-1): así, al convertir, entran todas. */
  public static final int MAXIMO_POR_RECLAMO = 3;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id_foto_reclamo")
  private Long id;

  @Column(name = "id_reclamo", nullable = false)
  private Long idReclamo;

  /** Reconocido por el contenido del archivo, no por lo que declara el canal. */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private TipoImagen tipo;

  @Column(name = "tamanio_bytes", nullable = false)
  private long tamanioBytes;

  @Column(nullable = false, length = 255)
  private String ubicacion;

  public static FotoReclamo nueva(
      Long idReclamo, TipoImagen tipo, long tamanioBytes, String ubicacion) {
    if (tamanioBytes <= 0) {
      throw new IllegalArgumentException("La foto no puede estar vacía.");
    }
    FotoReclamo foto = new FotoReclamo();
    foto.idReclamo = Objects.requireNonNull(idReclamo);
    foto.tipo = Objects.requireNonNull(tipo);
    foto.tamanioBytes = tamanioBytes;
    foto.ubicacion = Objects.requireNonNull(ubicacion);
    return foto;
  }
}
