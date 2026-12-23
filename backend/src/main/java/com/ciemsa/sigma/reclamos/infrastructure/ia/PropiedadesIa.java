package com.ciemsa.sigma.reclamos.infrastructure.ia;

import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuración del modelo de IA (#184). Un proveedor que no existe, o un valor que falta o es
 * negativo, no deja arrancar la app.
 */
@ConfigurationProperties("sigma.ia")
public record PropiedadesIa(
    Proveedor proveedor,
    Duration timeout,
    BigDecimal topeMensualUsd,
    BigDecimal precioEntradaUsdPorMillon,
    BigDecimal precioSalidaUsdPorMillon) {

  /** Cada uno es un adaptador de {@code ModeloIA}; con NINGUNO, solo preguntas fijas. */
  public enum Proveedor {
    NINGUNO,
    SIMULADO
  }

  public PropiedadesIa {
    if (proveedor == null) {
      throw invalida("proveedor");
    }
    if (timeout == null || !timeout.isPositive()) {
      throw invalida("timeout");
    }
    exigirNoNegativo(topeMensualUsd, "tope-mensual-usd");
    exigirNoNegativo(precioEntradaUsdPorMillon, "precio-entrada-usd-por-millon");
    exigirNoNegativo(precioSalidaUsdPorMillon, "precio-salida-usd-por-millon");
  }

  private static void exigirNoNegativo(BigDecimal valor, String propiedad) {
    if (valor == null || valor.signum() < 0) {
      throw invalida(propiedad);
    }
  }

  private static IllegalStateException invalida(String propiedad) {
    return new IllegalStateException("sigma.ia." + propiedad + " falta o no es válida.");
  }
}
