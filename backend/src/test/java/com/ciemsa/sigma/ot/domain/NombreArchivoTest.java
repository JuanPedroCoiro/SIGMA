package com.ciemsa.sigma.ot.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class NombreArchivoTest {

  @Test
  void sinCarpetasNiEspacios() {
    assertThat(NombreArchivo.limpiar("C:\\videos\\ cruce.mp4 ", "video")).isEqualTo("cruce.mp4");
    assertThat(NombreArchivo.limpiar("../../cruce.mov", "video")).isEqualTo("cruce.mov");
  }

  @Test
  void nuloOVacio_elPorDefecto() {
    assertThat(NombreArchivo.limpiar(null, "video")).isEqualTo("video");
    assertThat(NombreArchivo.limpiar("carpeta/", "video")).isEqualTo("video");
  }

  @Test
  void largo_seCortaEn255() {
    assertThat(NombreArchivo.limpiar("a".repeat(300), "video")).hasSize(255);
  }
}
