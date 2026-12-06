package com.ciemsa.sigma.ot.application;

import com.ciemsa.sigma.ot.domain.ColorMapa;
import com.ciemsa.sigma.ot.domain.EstadoIncidente;
import com.ciemsa.sigma.ot.domain.EstadoOT;
import com.ciemsa.sigma.ot.domain.MotivoPausa;
import com.ciemsa.sigma.ot.infrastructure.FilaMapaInstalacion;
import com.ciemsa.sigma.ot.infrastructure.MapaInstalacionesLectura;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Estado de las instalaciones para el mapa (HU-11, CU-20, RF-3). Cruza activos con incidentes y
 * OTs, así que vive en ot, como la ficha de la instalación. Sin paginar: la respuesta es liviana y
 * el mapa agrupa los marcadores si son muchos.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MapaInstalacionesService {

  /**
   * Motivo que no existe (el CHECK ck_pausa_ot_motivo no lo admite): reemplaza a la lista vacía,
   * porque {@code IN ()} no es SQL válido.
   */
  static final String MOTIVO_INEXISTENTE = "-";

  private static final List<String> ESTADOS_EN_CURSO =
      EstadoOT.EN_CURSO.stream().map(Enum::name).toList();

  private final MapaInstalacionesLectura lectura;
  private final Clock clock;

  /**
   * Las instalaciones activas, ordenadas por código, con el color calculado a la hora del Clock.
   */
  public List<InstalacionEnMapa> listar() {
    return lectura
        .filas(
            Instant.now(clock),
            ESTADOS_EN_CURSO,
            motivosQueReinician(MotivoPausa.values()),
            EstadoIncidente.EN_ESPERA_TERCERO.name())
        .stream()
        .map(MapaInstalacionesService::enMapa)
        .toList();
  }

  /**
   * Los motivos cuya pausa reinicia el SLA (hoy, TERCERO), tomados de {@link
   * MotivoPausa#reiniciaSla()} para no repetir la regla en el SQL. Nunca vacía.
   */
  static List<String> motivosQueReinician(MotivoPausa... motivos) {
    List<String> nombres =
        Arrays.stream(motivos).filter(MotivoPausa::reiniciaSla).map(Enum::name).toList();
    return nombres.isEmpty() ? List.of(MOTIVO_INEXISTENTE) : nombres;
  }

  private static InstalacionEnMapa enMapa(FilaMapaInstalacion fila) {
    return new InstalacionEnMapa(
        fila.id(),
        fila.codigo(),
        fila.nombre(),
        fila.rutaZona(),
        fila.latitud(),
        fila.longitud(),
        ColorMapa.de(fila.vencidas(), fila.enPlazo(), fila.enEspera()),
        fila.fallasAbiertas(),
        fila.proximoVencimiento());
  }
}
