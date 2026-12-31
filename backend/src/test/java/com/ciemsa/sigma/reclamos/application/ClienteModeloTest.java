package com.ciemsa.sigma.reclamos.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.ciemsa.sigma.reclamos.domain.ModeloIA;
import com.ciemsa.sigma.reclamos.domain.ModeloNoDisponibleException;
import com.ciemsa.sigma.reclamos.domain.RespuestaModelo;
import com.ciemsa.sigma.reclamos.infrastructure.ia.PropiedadesIa;
import com.ciemsa.sigma.reclamos.infrastructure.ia.PropiedadesIa.Proveedor;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;

/** La puerta compartida al modelo de IA (#185): gasto, corte por tiempo, fallas y duración. */
@ExtendWith(OutputCaptureExtension.class)
class ClienteModeloTest {

  private static final RespuestaModelo RESPUESTA =
      new RespuestaModelo("{\"a\":\"secreto\"}", 70, 5);

  private final GastoModeloService gasto = mock(GastoModeloService.class);
  private final ClienteModelo cliente = cliente(mock(ModeloIA.class), gasto, Duration.ofSeconds(8));

  @BeforeEach
  void conPresupuesto() {
    when(gasto.quedaMargen()).thenReturn(true);
  }

  /** También lo usan los tests del intérprete y de la propuesta; {@code modelo} null = ninguno. */
  static ClienteModelo cliente(ModeloIA modelo, GastoModeloService gasto, Duration timeout) {
    StaticListableBeanFactory beans = new StaticListableBeanFactory();
    if (modelo != null) {
      beans.addBean("modelo", modelo);
    }
    return new ClienteModelo(
        beans.getBeanProvider(ModeloIA.class),
        gasto,
        new PropiedadesIa(
            Proveedor.SIMULADO,
            timeout,
            BigDecimal.TEN,
            BigDecimal.ONE,
            BigDecimal.ONE,
            null,
            null));
  }

  @Test
  void responde_sumaElGastoYLogueaLaDuracionSinTextos(CapturedOutput salida) {
    assertThat(cliente.llamar("proponer", m -> RESPUESTA)).contains(RESPUESTA);

    verify(gasto).registrar(70, 5);
    assertThat(salida.getOut())
        .containsPattern("operación=proponer respondió=sí ms=\\d+ tokensEntrada=70 tokensSalida=5")
        .doesNotContain("secreto");
  }

  @Test
  void falla_vacioConLaDuracionYSinElMensaje(CapturedOutput salida) {
    assertThat(cliente.llamar("proponer", falla(new IllegalStateException("secreto")))).isEmpty();
    assertThat(cliente.llamar("interpretar", falla(new ModeloNoDisponibleException(503))))
        .isEmpty();
    assertThat(cliente.llamar("interpretar", m -> null)).isEmpty();

    verify(gasto, times(3)).registrar(0, 0);
    assertThat(salida.getOut())
        .containsPattern("operación=proponer respondió=no ms=\\d+ tokensEntrada=0 tokensSalida=0")
        .containsPattern("operación=interpretar respondió=no ms=\\d+")
        .contains("IllegalStateException")
        .contains("status 503")
        .doesNotContain("secreto");
  }

  @Test
  void noRespondeATiempo_seCortaYLogueaLaDuracion(CapturedOutput salida) throws Exception {
    CountDownLatch cortado = new CountDownLatch(1);
    ClienteModelo apurado = cliente(mock(ModeloIA.class), gasto, Duration.ofMillis(100));

    assertThat(
            apurado.llamar(
                "proponer",
                m -> {
                  try {
                    new CountDownLatch(1).await();
                  } catch (InterruptedException ex) {
                    cortado.countDown();
                  }
                  return null;
                }))
        .isEmpty();

    assertThat(cortado.await(5, TimeUnit.SECONDS)).isTrue();
    verify(gasto).registrar(0, 0);
    assertThat(salida.getOut())
        .contains("no respondió en PT0.1S")
        .containsPattern("operación=proponer respondió=no ms=\\d{3,}");
  }

  @Test
  void topeAlcanzado_noLlama() {
    when(gasto.quedaMargen()).thenReturn(false);

    assertThat(cliente.llamar("proponer", falla(new AssertionError("no debía llamar")))).isEmpty();

    verify(gasto, never()).registrar(anyLong(), anyLong());
  }

  @Test
  void noSePuedeControlarElGasto_vacio() {
    doThrow(new DataAccessResourceFailureException("sin base")).when(gasto).quedaMargen();

    assertThat(cliente.llamar("proponer", m -> RESPUESTA)).isEmpty();
  }

  @Test
  void sinModelo_noDisponibleYVacio() {
    GastoModeloService sinUsar = mock(GastoModeloService.class);
    ClienteModelo ninguno = cliente(null, sinUsar, Duration.ofSeconds(8));

    assertThat(ninguno.disponible()).isFalse();
    assertThat(ninguno.llamar("proponer", m -> RESPUESTA)).isEmpty();
    verifyNoInteractions(sinUsar);
  }

  private static Function<ModeloIA, RespuestaModelo> falla(Throwable falla) {
    return m -> {
      if (falla instanceof Error error) {
        throw error;
      }
      throw (RuntimeException) falla;
    };
  }
}
