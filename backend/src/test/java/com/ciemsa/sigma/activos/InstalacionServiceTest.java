package com.ciemsa.sigma.activos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.when;

import com.ciemsa.sigma.activos.dto.InstalacionCandidata;
import com.ciemsa.sigma.activos.dto.InstalacionCercana;
import com.ciemsa.sigma.activos.dto.InstalacionFicha;
import com.ciemsa.sigma.activos.dto.InstalacionResponse;
import com.ciemsa.sigma.shared.domain.NoEncontradoException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class InstalacionServiceTest {

  @Mock private InstalacionRepository instalacionRepository;
  @InjectMocks private InstalacionService instalacionService;

  @Test
  void patronSinTildes_conMayusculasYTildes_lasQuita() {
    assertThat(InstalacionService.patronSinTildes("  Peñarol ÁVILA ")).isEqualTo("penarol avila");
  }

  @Test
  void patronSinTildes_conComodines_losEscapa() {
    assertThat(InstalacionService.patronSinTildes("10%_a!b")).isEqualTo("10!%!_a!!b");
  }

  // --- Búsqueda de lo que escribe una persona (#184) ---

  @ParameterizedTest(name = "«{0}» → {1}")
  @CsvSource(
      delimiter = '|',
      nullValues = "ninguna",
      value = {
        "Ruta 5 y 48|A-01",
        "ruta 5 y ruta 48|A-01",
        "el semáforo de la Ruta 5, km 35|A-02",
        "Ruta 9 km 26|DEV-004",
        "ruta 9 kilómetro 26|DEV-004",
        "Ruta9 km26|DEV-004",
        "dev-004|DEV-004",
        "DEV 004|DEV-004",
        "no anda el dev004, está apagado|DEV-004",
        "penarol|A-03",
        "Peñarol|A-03",
        "Ruta 5|A-01 A-02",
        "ruta 3|ninguna",
        "35 y 48|ninguna",
        "es en Ruta 9 km 26|DEV-004",
        "está en la Ruta 9, km 26|DEV-004",
        "queda en Ruta 9 y km 26|DEV-004",
        "Hola, creo que es el semáforo que está en Ruta 9 a la altura del km 26|DEV-004",
        "semáforo|ninguna",
        "está en el cruce|ninguna",
        "el semáforo del cruce|ninguna",
        "?|ninguna"
      })
  void buscarPorTexto_todasLasPalabrasEnteras(String texto, String esperadas) {
    when(instalacionRepository.findByActivaTrueOrderByCodigoAsc()).thenReturn(red());

    assertThat(instalacionService.buscarPorTexto(texto))
        .extracting(InstalacionResponse::codigo)
        .containsExactlyElementsOf(esperadas == null ? List.of() : List.of(esperadas.split(" ")));
  }

  @Test
  void buscarPorCodigoEnTexto_soloElCodigo() {
    when(instalacionRepository.findByActivaTrueOrderByCodigoAsc()).thenReturn(red());

    assertThat(instalacionService.buscarPorCodigoEnTexto("se rompió el A01"))
        .extracting(InstalacionResponse::codigo)
        .containsExactly("A-01");
    assertThat(instalacionService.buscarPorCodigoEnTexto("Ruta 5 y 48")).isEmpty();
  }

  @Test
  void activasCercanas_enOrdenYSinLasLejanas() {
    when(instalacionRepository.findByActivaTrueOrderByCodigoAsc())
        .thenReturn(
            List.of(
                en("LEJOS", "-34.920000"), // unos 2.200 m
                en("MEDIA", "-34.910000"), // unos 1.100 m
                en("CERCA", "-34.901000"))); // unos 110 m

    List<InstalacionCercana> cercanas =
        instalacionService.activasCercanas(
            new BigDecimal("-34.900000"), new BigDecimal("-56.100000"), 2000, 3);

    assertThat(cercanas).extracting(InstalacionCercana::codigo).containsExactly("CERCA", "MEDIA");
    assertThat(cercanas.getFirst().metros()).isBetween(110L, 112L);
  }

  @Test
  void activasCercanas_noPasaDelMaximo() {
    when(instalacionRepository.findByActivaTrueOrderByCodigoAsc())
        .thenReturn(List.of(en("A", "-34.900001"), en("B", "-34.900002"), en("C", "-34.900003")));

    assertThat(
            instalacionService.activasCercanas(
                new BigDecimal("-34.900000"), new BigDecimal("-56.100000"), 2000, 2))
        .extracting(InstalacionCercana::codigo)
        .containsExactly("A", "B");
  }

  // --- Candidatas para la propuesta de la IA (#185) ---

  @Test
  void candidatasActivas_llevanLaDireccionYNoLosMetros() {
    when(instalacionRepository.findByActivaTrueOrderByCodigoAsc()).thenReturn(red());

    assertThat(instalacionService.candidatasActivas())
        .hasSize(4)
        .contains(
            new InstalacionCandidata(null, "DEV-004", "Cruce Dev 04", "Ruta 9", "Km 26", null));
  }

  @Test
  void candidatasCercanas_enOrdenConSusMetrosYSinLasLejanas() {
    when(instalacionRepository.findByActivaTrueOrderByCodigoAsc())
        .thenReturn(
            List.of(
                en("LEJOS", "-34.920000"), en("MEDIA", "-34.910000"), en("CERCA", "-34.901000")));
    BigDecimal latitud = new BigDecimal("-34.900000");
    BigDecimal longitud = new BigDecimal("-56.100000");

    assertThat(instalacionService.candidatasCercanas(latitud, longitud, 2000, 10))
        .extracting(InstalacionCandidata::codigo, InstalacionCandidata::metros)
        .containsExactly(tuple("CERCA", 111L), tuple("MEDIA", 1112L));
    assertThat(instalacionService.candidatasCercanas(latitud, longitud, 2000, 1)).hasSize(1);
  }

  private static List<Instalacion> red() {
    return List.of(
        instalacion("A-01", "Ruta 5 y Ruta 48", "Canelones", null),
        instalacion("A-02", "Cruce Dos", "Ruta 5", "Km 35"),
        instalacion("A-03", "Camino Peñarol", "Montevideo", null),
        instalacion("DEV-004", "Cruce Dev 04", "Ruta 9", "Km 26"));
  }

  private static Instalacion instalacion(
      String codigo, String nombre, String rutaZona, String direccion) {
    Instalacion instalacion =
        Instalacion.crear(
            codigo,
            nombre,
            rutaZona,
            new BigDecimal("-34.900000"),
            new BigDecimal("-56.100000"),
            3L);
    ReflectionTestUtils.setField(instalacion, "direccion", direccion);
    return instalacion;
  }

  private static Instalacion en(String codigo, String latitud) {
    return Instalacion.crear(
        codigo, "Cruce", "Montevideo", new BigDecimal(latitud), new BigDecimal("-56.100000"), 3L);
  }

  @Test
  void obtenerFicha_existente_devuelveSusDatosSinTipoNiDireccion() {
    Instalacion instalacion =
        Instalacion.crear(
            "MVD-1",
            "Cruce de prueba",
            "Montevideo",
            new BigDecimal("-34.900000"),
            new BigDecimal("-56.100000"),
            3L);
    when(instalacionRepository.findById(7L)).thenReturn(Optional.of(instalacion));

    InstalacionFicha ficha = instalacionService.obtenerFicha(7L);

    assertThat(ficha.codigo()).isEqualTo("MVD-1");
    assertThat(ficha.idOrganismo()).isEqualTo(3L);
    assertThat(ficha.tipo()).isNull();
    assertThat(ficha.direccion()).isNull();
    assertThat(ficha.activa()).isTrue();
  }

  @Test
  void obtenerFicha_inexistente_lanzaNoEncontrado() {
    when(instalacionRepository.findById(99L)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> instalacionService.obtenerFicha(99L))
        .isInstanceOf(NoEncontradoException.class)
        .hasMessageContaining("99");
  }
}
