package com.ciemsa.sigma.reclamos.domain;

import com.ciemsa.sigma.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Un mensaje de la conversación del reclamo, que el Operador ve en la bandeja (#186). */
@Entity
@Table(name = "mensaje_reclamo")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MensajeReclamo extends BaseEntity {

  private static final int LARGO_TEXTO = 4000;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id_mensaje_reclamo")
  private Long id;

  @Column(name = "id_reclamo", nullable = false)
  private Long idReclamo;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private AutorMensaje autor;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10)
  private TipoMensaje tipo;

  /** El texto, o una descripción de la foto o de la ubicación; puede venir vacío. */
  @Column(length = LARGO_TEXTO)
  private String texto;

  @Column(name = "enviado_en", nullable = false)
  private Instant enviadoEn;

  public static MensajeReclamo nuevo(
      Long idReclamo, AutorMensaje autor, TipoMensaje tipo, String texto, Instant enviadoEn) {
    MensajeReclamo mensaje = new MensajeReclamo();
    mensaje.idReclamo = Objects.requireNonNull(idReclamo);
    mensaje.autor = Objects.requireNonNull(autor);
    mensaje.tipo = Objects.requireNonNull(tipo);
    mensaje.texto = recortar(texto);
    mensaje.enviadoEn = Objects.requireNonNull(enviadoEn);
    return mensaje;
  }

  /** Telegram acepta hasta 4096 caracteres: lo que pase de 4000 se corta en lugar de fallar. */
  private static String recortar(String texto) {
    if (texto == null || texto.isBlank()) {
      return null;
    }
    String limpio = texto.strip();
    if (limpio.length() <= LARGO_TEXTO) {
      return limpio;
    }
    // Sin partir un emoji, que son dos caracteres: la base rechazaría la mitad suelta
    boolean parteUno = Character.isHighSurrogate(limpio.charAt(LARGO_TEXTO - 1));
    return limpio.substring(0, parteUno ? LARGO_TEXTO - 1 : LARGO_TEXTO);
  }
}
