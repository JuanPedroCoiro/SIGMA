package com.ciemsa.sigma.reclamos.infrastructure;

import com.ciemsa.sigma.reclamos.domain.UsoModeloIa;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** Cada método corre en su propia transacción corta: nunca abierta mientras se llama al modelo. */
public interface UsoModeloIaRepository extends JpaRepository<UsoModeloIa, Long> {

  Optional<UsoModeloIa> findByMes(LocalDate mes);

  /** Suma una llamada al mes, y crea la fila con la primera. */
  @Modifying
  @Transactional
  @Query(
      value =
          """
          insert into uso_modelo_ia as u
            (mes, llamadas, tokens_entrada, tokens_salida, costo_usd, creado_en, modificado_en)
          values (:mes, 1, :entrada, :salida, :costo, :ahora, :ahora)
          on conflict (mes) do update set
            llamadas = u.llamadas + 1,
            tokens_entrada = u.tokens_entrada + excluded.tokens_entrada,
            tokens_salida = u.tokens_salida + excluded.tokens_salida,
            costo_usd = u.costo_usd + excluded.costo_usd,
            modificado_en = excluded.modificado_en,
            version = u.version + 1
          """,
      nativeQuery = true)
  void sumarLlamada(
      @Param("mes") LocalDate mes,
      @Param("entrada") long entrada,
      @Param("salida") long salida,
      @Param("costo") BigDecimal costo,
      @Param("ahora") Instant ahora);

  /** 1 solo la primera vez del mes: a quien le toca, avisa en el log. */
  @Modifying
  @Transactional
  @Query(
      "update UsoModeloIa u set u.topeAvisadoEn = :ahora, u.version = u.version + 1"
          + " where u.mes = :mes and u.topeAvisadoEn is null")
  int marcarTopeAvisado(@Param("mes") LocalDate mes, @Param("ahora") Instant ahora);
}
