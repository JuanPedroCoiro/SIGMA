package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Datos ficticios. */
class EnmascaradorDatosPersonalesTest {

  @ParameterizedTest
  @ValueSource(
      strings = {
        "099123456",
        "099 123 456",
        "099-12-34-56",
        "099.123.456",
        "99 123 456",
        "+598 99 123 456",
        "+59899123456",
        "0059899123456",
        "598 99 123 456",
        "2400 1234",
        "4722-1234",
        "+54 9 11 1234 5678"
      })
  void telefono(String telefono) {
    assertThat(EnmascaradorDatosPersonales.tapar("llamame al " + telefono + ", gracias"))
        .isEqualTo("llamame al [teléfono], gracias");
    assertThat(EnmascaradorDatosPersonales.tapar("cel" + telefono)).doesNotContainPattern("\\d");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"1.234.567-8", "1234567-8", "12345678", "1 234 567 8", "123.456-7", "1234567"})
  void cedula(String cedula) {
    assertThat(EnmascaradorDatosPersonales.tapar("mi CI es " + cedula + "."))
        .isEqualTo("mi CI es [cédula].");
  }

  @ParameterizedTest
  @ValueSource(strings = {"ana.perez@example.com", "ANA+1@correo.example.com.uy"})
  void correo(String correo) {
    assertThat(EnmascaradorDatosPersonales.tapar("escribime a " + correo + " por favor"))
        .isEqualTo("escribime a [correo] por favor");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "DEV-004",
        "dev 004",
        "MVD-12345678",
        "Ruta 5 y 48",
        "Ruta 9 km 26",
        "Ruta 1 km 121,500",
        "Av. Italia 2345 esquina 8 de Octubre",
        "la roja no prende desde las 14:30 del 19/12/2026"
      })
  void loQueNoEsPersonal_quedaIgual(String texto) {
    assertThat(EnmascaradorDatosPersonales.tapar(texto)).isEqualTo(texto);
  }

  @Test
  void codigoPegadoAUnTelefono_quedaElCodigo() {
    assertThat(EnmascaradorDatosPersonales.tapar("DEV-004 099 123 456"))
        .isEqualTo("DEV-004 [teléfono]");
    assertThat(EnmascaradorDatosPersonales.tapar("dev 004 099 123 456"))
        .isEqualTo("dev 004 [teléfono]");
  }
}
