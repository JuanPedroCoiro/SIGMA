package com.ciemsa.sigma.ot.application;

import java.time.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El detalle de una OT (#39, #57): quién la puede ver lo decide {@link AccesoOt#buscar} (desde
 * #112, un técnico ve cualquiera, en solo lectura; {@code puedeOperar} dice si la puede operar).
 * Antes estaba en PausaOtService (#127).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DetalleOtService {

  private final AccesoOt accesoOt;
  private final ArmadorDetalleOt armadorDetalleOt;
  private final Clock clock;

  public DetalleOt obtener(Long idOrdenTrabajo) {
    return armadorDetalleOt.armar(accesoOt.buscar(idOrdenTrabajo), Instant.now(clock));
  }
}
