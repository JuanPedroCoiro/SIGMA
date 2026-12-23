package com.ciemsa.sigma.reclamos.domain;

import com.ciemsa.sigma.shared.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Lo que se usó del modelo de IA en un mes, para el tope de gasto (#184). Sin textos. Se suma con
 * un {@code ON CONFLICT DO UPDATE} desde el repositorio, por eso no tiene fábrica.
 */
@Entity
@Table(name = "uso_modelo_ia")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UsoModeloIa extends BaseEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  @Column(name = "id_uso_modelo_ia")
  private Long id;

  /** El día 1 del mes, en la hora de Montevideo. */
  @Column(nullable = false)
  private LocalDate mes;

  @Column(nullable = false)
  private int llamadas;

  @Column(name = "tokens_entrada", nullable = false)
  private long tokensEntrada;

  @Column(name = "tokens_salida", nullable = false)
  private long tokensSalida;

  @Column(name = "costo_usd", nullable = false, precision = 12, scale = 6)
  private BigDecimal costoUsd;

  /** Cuándo se avisó en el log que se llegó al tope: una vez por mes. */
  @Column(name = "tope_avisado_en")
  private Instant topeAvisadoEn;
}
