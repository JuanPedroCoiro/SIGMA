package com.ciemsa.sigma.pendientes;

import com.ciemsa.sigma.shared.api.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * OTs que esperan la verificación remota (HU-09, CU-5 3b, #167): los mismos roles que pueden
 * verificar (VerificacionOtController).
 */
@RestController
@RequestMapping("/api/v1/pendientes")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('OPERADOR', 'JEFATURA')")
class PorVerificarController {

  private final PorVerificarService porVerificarService;

  /** Las Cerradas técnicamente sin verificar, de la que espera hace más tiempo, paginadas. */
  @GetMapping("/por-verificar")
  PageResponse<OrdenPorVerificar> porVerificar(@PageableDefault(size = 20) Pageable pageable) {
    return PageResponse.de(porVerificarService.ordenes(pageable));
  }
}
