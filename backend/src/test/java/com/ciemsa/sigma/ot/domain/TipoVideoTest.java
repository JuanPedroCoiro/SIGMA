package com.ciemsa.sigma.ot.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class TipoVideoTest {

  @Test
  void ftypConMarcaIsom_esMp4() {
    assertThat(TipoVideo.detectar(ftyp("isom"))).contains(TipoVideo.MP4);
  }

  @Test
  void ftypConOtraMarcaMp4_esMp4() {
    assertThat(TipoVideo.detectar(ftyp("mp42"))).contains(TipoVideo.MP4);
  }

  @Test
  void ftypConMarcaQt_esMov() {
    assertThat(TipoVideo.detectar(ftyp("qt  "))).contains(TipoVideo.MOV);
  }

  @Test
  void ebml_esWebm() {
    assertThat(TipoVideo.detectar(bytes(0x1A, 0x45, 0xDF, 0xA3, 0x9F, 0x42)))
        .contains(TipoVideo.WEBM);
  }

  @Test
  void texto_noEsVideo() {
    assertThat(TipoVideo.detectar("no soy un video".getBytes(StandardCharsets.UTF_8))).isEmpty();
  }

  @Test
  void unaFoto_noEsVideo() {
    assertThat(TipoVideo.detectar(bytes(0xFF, 0xD8, 0xFF, 0xE0, 0, 0, 0, 0, 0, 0, 0, 0))).isEmpty();
  }

  @Test
  void ftypSinMarca_noEsVideo() {
    assertThat(TipoVideo.detectar(bytes(0, 0, 0, 0x18, 'f', 't', 'y', 'p', 'i', 's'))).isEmpty();
  }

  @Test
  void cortoOVacio_noEsVideo() {
    assertThat(TipoVideo.detectar(bytes(0x1A, 0x45))).isEmpty();
    assertThat(TipoVideo.detectar(new byte[0])).isEmpty();
  }

  /** Caja ftyp de 24 bytes con la marca dada, como empiezan los MP4 y los MOV. */
  static byte[] ftyp(String marca) {
    byte[] resultado = new byte[24];
    resultado[3] = 0x18;
    System.arraycopy("ftyp".getBytes(StandardCharsets.US_ASCII), 0, resultado, 4, 4);
    System.arraycopy(marca.getBytes(StandardCharsets.US_ASCII), 0, resultado, 8, 4);
    return resultado;
  }

  private static byte[] bytes(int... valores) {
    byte[] resultado = new byte[valores.length];
    for (int i = 0; i < valores.length; i++) {
      resultado[i] = (byte) valores[i];
    }
    return resultado;
  }
}
