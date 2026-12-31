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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Marca de un mensaje ya recibido por un canal (#183): el canal reintenta y la app se reinicia, así
 * que los repetidos se controlan en la base. Solo el canal y el id externo, nunca el contenido. Se
 * inserta con {@code ON CONFLICT DO NOTHING} desde el repositorio, por eso no tiene fábrica.
 */
@Entity
@Table(name = "mensaje_recibido")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MensajeRecibido extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id_mensaje_recibido")
  private Long id;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private CanalReclamo canal;

  @Column(name = "id_externo", nullable = false, length = 100)
  private String idExterno;

  @Column(name = "recibido_en", nullable = false)
  private Instant recibidoEn;
}
