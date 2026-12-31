package com.ciemsa.sigma.reclamos.application;

import java.util.regex.Pattern;

/**
 * Tapa correos, teléfonos y cédulas antes de mandar un texto al modelo de IA (#184, R16). Ante la
 * duda tapa, pero deja enteros los códigos de instalación («DEV-004»), las rutas y los kilómetros.
 * No puede reconocer un nombre escrito en medio del texto: por eso la bienvenida pide no ponerlo.
 */
final class EnmascaradorDatosPersonales {

  static final String CORREO = "[correo]";
  static final String TELEFONO = "[teléfono]";
  static final String CEDULA = "[cédula]";

  /** No arranca en medio de un número ni es la parte numérica de un código («DEV-…»). */
  private static final String INICIO = "(?<!\\d)(?<!\\p{L}-)";

  private static final String FIN = "(?!\\d)";
  private static final String SEPARADOR = "[\\s.-]?";

  private static final Pattern CORREOS =
      Pattern.compile("[\\p{L}\\p{N}._%+-]+@[\\p{L}\\p{N}-]+(?:\\.[\\p{L}\\p{N}-]+)+");

  private static final Pattern TELEFONOS =
      Pattern.compile(
          // con código de país: +598 99 123 456, +54 9 11...
          "\\+\\d(?:"
              + SEPARADOR
              + "\\d){7,13}"
              + FIN
              // 598 99 123 456, 00598... No «00» solo: es el arranque de «DEV-004»
              + "|"
              + INICIO
              + "(?:00)?598(?:"
              + SEPARADOR
              + "\\d){8,9}"
              + FIN
              // celular: 099 123 456, 099-12-34-56
              + "|"
              + INICIO
              + "09(?:"
              + SEPARADOR
              + "\\d){7}"
              + FIN
              // celular sin el cero: 99 123 456
              + "|"
              + INICIO
              + "9\\d[\\s.-]\\d{3}"
              + SEPARADOR
              + "\\d{3}"
              + FIN
              // fijo: 2400 1234, 4722-1234
              + "|"
              + INICIO
              + "[24]\\d{3}[\\s.-]\\d{4}"
              + FIN
              // cualquier número largo
              + "|"
              + INICIO
              + "\\d{9,}");

  private static final Pattern CEDULAS =
      Pattern.compile(
          // 1.234.567-8, 1234567-8, 12345678
          INICIO
              + "\\d\\.?\\d{3}\\.?\\d{3}[-/\\s]?\\d"
              + FIN
              // 1 234 567 8
              + "|"
              + INICIO
              + "\\d\\s\\d{3}\\s\\d{3}[-/\\s]?\\d"
              + FIN
              // 123.456-7, 1234567
              + "|"
              + INICIO
              + "\\d{3}\\.?\\d{3}[-/]?\\d"
              + FIN);

  private EnmascaradorDatosPersonales() {}

  static String tapar(String texto) {
    String sinCorreos = CORREOS.matcher(texto).replaceAll(CORREO);
    String sinTelefonos = TELEFONOS.matcher(sinCorreos).replaceAll(TELEFONO);
    return CEDULAS.matcher(sinTelefonos).replaceAll(CEDULA);
  }
}
