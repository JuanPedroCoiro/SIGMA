package com.ciemsa.sigma.reclamos.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ciemsa.sigma.reclamos.domain.FotoRechazadaException.Motivo;
import com.ciemsa.sigma.shared.archivos.TipoImagen;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class FotoRecibidaTest {

  private static final long TOPE = 10L * 1024 * 1024;
  private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00};
  private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
  private static final byte[] WEBP = "RIFF0000WEBP".getBytes(StandardCharsets.US_ASCII);

  @Test
  void de_reconoceElTipoPorLosBytes() {
    assertThat(FotoRecibida.de(JPEG, TOPE).tipo()).isEqualTo(TipoImagen.JPEG);
    assertThat(FotoRecibida.de(PNG, TOPE).tipo()).isEqualTo(TipoImagen.PNG);
    assertThat(FotoRecibida.de(WEBP, TOPE).tipo()).isEqualTo(TipoImagen.WEBP);
  }

  @Test
  void de_noEsImagen_rechaza() {
    byte[] pdf = "%PDF-1.7".getBytes(StandardCharsets.US_ASCII);

    assertThatThrownBy(() -> FotoRecibida.de(pdf, TOPE))
        .isInstanceOfSatisfying(
            FotoRechazadaException.class,
            ex -> assertThat(ex.getMotivo()).isEqualTo(Motivo.NO_ES_IMAGEN));
  }

  @Test
  void de_vacia_rechazaComoNoImagen() {
    assertThatThrownBy(() -> FotoRecibida.de(new byte[0], TOPE))
        .isInstanceOfSatisfying(
            FotoRechazadaException.class,
            ex -> assertThat(ex.getMotivo()).isEqualTo(Motivo.NO_ES_IMAGEN));
  }

  @Test
  void de_pasaDelTope_rechaza() {
    byte[] grande = new byte[(int) TOPE + 1];
    System.arraycopy(JPEG, 0, grande, 0, JPEG.length);

    assertThatThrownBy(() -> FotoRecibida.de(grande, TOPE))
        .isInstanceOfSatisfying(
            FotoRechazadaException.class,
            ex -> assertThat(ex.getMotivo()).isEqualTo(Motivo.DEMASIADO_GRANDE));
  }

  @Test
  void de_justoEnElTope_seAcepta() {
    byte[] justo = new byte[(int) TOPE];
    System.arraycopy(JPEG, 0, justo, 0, JPEG.length);

    assertThat(FotoRecibida.de(justo, TOPE).contenido()).hasSize((int) TOPE);
  }
}
