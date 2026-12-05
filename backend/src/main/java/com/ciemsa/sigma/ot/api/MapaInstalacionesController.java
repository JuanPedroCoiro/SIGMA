package com.ciemsa.sigma.ot.api;

import com.ciemsa.sigma.ot.application.MapaInstalacionesService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Mapa de instalaciones con su estado (HU-11, CU-20). El técnico también lo ve (decisión del
 * 05/12). Sin paginar. El mapa del registro de incidentes (#70) sigue en {@code
 * /api/v1/instalaciones/mapa}, sin colores.
 */
@RestController
@RequestMapping("/api/v1/mapa/instalaciones")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('TECNICO','OPERADOR','JEFATURA')")
public class MapaInstalacionesController {

  private final MapaInstalacionesService mapaInstalacionesService;

  @GetMapping
  public List<InstalacionEnMapaResponse> listar() {
    return mapaInstalacionesService.listar().stream().map(InstalacionEnMapaResponse::de).toList();
  }
}
