package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.domain.UsoModeloIa;
import com.ciemsa.sigma.reclamos.infrastructure.UsoModeloIaRepository;
import com.ciemsa.sigma.reclamos.infrastructure.ia.PropiedadesIa;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Tope de gasto mensual del modelo de IA (#184). Se controla antes de cada llamada, así que se
 * puede pasar, como mucho, por una. El mes es el de Montevideo. Sin transacción propia: cada
 * consulta del repositorio corre en la suya.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GastoModeloService {

  private static final BigDecimal MILLON = BigDecimal.valueOf(1_000_000);

  /** Los decimales de costo_usd. */
  private static final int DECIMALES = 6;

  private final UsoModeloIaRepository usos;
  private final PropiedadesIa propiedades;
  private final Clock clock;
  private final ZoneId zonaHoraria;

  /** Si queda margen este mes. La primera vez que no, lo avisa en el log. */
  public boolean quedaMargen() {
    LocalDate mes = mesActual();
    Optional<UsoModeloIa> uso = usos.findByMes(mes);
    BigDecimal gastado = uso.map(UsoModeloIa::getCostoUsd).orElse(BigDecimal.ZERO);
    if (gastado.compareTo(propiedades.topeMensualUsd()) < 0) {
      return true;
    }
    if (uso.isPresent()
        && uso.get().getTopeAvisadoEn() == null
        && usos.marcarTopeAvisado(mes, clock.instant()) == 1) {
      log.warn(
          "Se llegó al tope de gasto del modelo de IA de {} USD: hasta el mes que viene, la"
              + " conversación sigue con preguntas fijas y los reclamos quedan sin propuesta",
          propiedades.topeMensualUsd());
    }
    return false;
  }

  /** Suma una llamada. Si falló o venció, con 0 tokens: el proveedor no dijo cuántos usó. */
  public void registrar(long tokensEntrada, long tokensSalida) {
    long entrada = Math.max(0, tokensEntrada);
    long salida = Math.max(0, tokensSalida);
    usos.sumarLlamada(mesActual(), entrada, salida, costo(entrada, salida), clock.instant());
  }

  private BigDecimal costo(long entrada, long salida) {
    return propiedades
        .precioEntradaUsdPorMillon()
        .multiply(BigDecimal.valueOf(entrada))
        .add(propiedades.precioSalidaUsdPorMillon().multiply(BigDecimal.valueOf(salida)))
        .divide(MILLON, DECIMALES, RoundingMode.CEILING);
  }

  private LocalDate mesActual() {
    return LocalDate.ofInstant(clock.instant(), zonaHoraria).withDayOfMonth(1);
  }
}
