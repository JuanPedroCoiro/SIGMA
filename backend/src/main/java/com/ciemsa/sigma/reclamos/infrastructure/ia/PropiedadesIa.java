package com.ciemsa.sigma.reclamos.infrastructure.ia;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuración del modelo de IA (#184). Un proveedor que no existe, o un valor que falta o es
 * negativo, no deja arrancar la app. Un proveedor real exige además la clave, el modelo y los dos
 * precios mayores que 0 (con 0, el tope de gasto nunca corta), y el error nombra la variable. Ni
 * los errores ni {@link #toString()} muestran la clave.
 */
@ConfigurationProperties("sigma.ia")
public record PropiedadesIa(
    Proveedor proveedor,
    Duration timeout,
    BigDecimal topeMensualUsd,
    BigDecimal precioEntradaUsdPorMillon,
    BigDecimal precioSalidaUsdPorMillon,
    String clave,
    String modelo) {

  /** Cada uno es un adaptador de {@code ModeloIA}; con NINGUNO, solo preguntas fijas. */
  public enum Proveedor {
    NINGUNO(false),
    SIMULADO(false),
    ANTHROPIC(true);

    private final boolean real;

    Proveedor(boolean real) {
      this.real = real;
    }
  }

  /**
   * Sin espacios, saltos de línea ni tildes: el cliente HTTP rechaza un header así con un error que
   * muestra el valor.
   */
  private static final Pattern CLAVE = Pattern.compile("[!-~]+");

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
    if (proveedor.real) {
      exigir(clave != null && !clave.isBlank(), "SIGMA_IA_CLAVE", "la clave de la API");
      exigir(
          CLAVE.matcher(clave).matches(),
          "SIGMA_IA_CLAVE",
          "la clave de la API, sin espacios, saltos de línea ni tildes");
      exigir(modelo != null && !modelo.isBlank(), "SIGMA_IA_MODELO", "el nombre del modelo");
      exigir(
          precioEntradaUsdPorMillon.signum() > 0,
          "SIGMA_IA_PRECIO_ENTRADA",
          "el precio de entrada, mayor que 0");
      exigir(
          precioSalidaUsdPorMillon.signum() > 0,
          "SIGMA_IA_PRECIO_SALIDA",
          "el precio de salida, mayor que 0");
    }
  }

  private static void exigirNoNegativo(BigDecimal valor, String propiedad) {
    if (valor == null || valor.signum() < 0) {
      throw invalida(propiedad);
    }
  }

  private static void exigir(boolean cumple, String variable, String que) {
    if (!cumple) {
      throw new IllegalStateException("El proveedor de IA necesita " + variable + ": " + que + ".");
    }
  }

  private static IllegalStateException invalida(String propiedad) {
    return new IllegalStateException("sigma.ia." + propiedad + " falta o no es válida.");
  }

  /** Sin la clave. */
  @Override
  public String toString() {
    return "PropiedadesIa[proveedor=%s, modelo=%s, timeout=%s, topeMensualUsd=%s]"
        .formatted(proveedor, modelo, timeout, topeMensualUsd);
  }
}
