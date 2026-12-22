package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.infrastructure.MensajeRecibidoRepository;
import java.time.Clock;
import java.time.Duration;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Borra las marcas de mensajes recibidos que ya no pueden repetirse (#183). Corre a los 5 minutos
 * de cada arranque y después cada 12 horas, no a una hora fija: con cero réplicas mínimas la app
 * suele estar apagada de madrugada.
 */
@Slf4j
@Service
public class LimpiezaMensajesRecibidosService {

  private final MensajeRecibidoRepository recibidos;
  private final Clock clock;
  private final Duration retencion;

  public LimpiezaMensajesRecibidosService(
      MensajeRecibidoRepository recibidos,
      Clock clock,
      @Value("${sigma.canales.retencion-ids}") Duration retencion) {
    this.recibidos = recibidos;
    this.clock = clock;
    this.retencion = retencion;
  }

  @Scheduled(fixedDelayString = "PT12H", initialDelayString = "PT5M")
  public void borrarViejos() {
    int borrados = recibidos.borrarRecibidosAntesDe(clock.instant().minus(retencion));
    log.debug("{} marcas de mensajes recibidos borradas", borrados);
  }
}
