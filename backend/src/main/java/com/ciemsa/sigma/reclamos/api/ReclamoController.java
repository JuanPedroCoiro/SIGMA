package com.ciemsa.sigma.reclamos.api;

import com.ciemsa.sigma.ot.api.IncidenteResponse;
import com.ciemsa.sigma.reclamos.application.ArchivoFotoReclamo;
import com.ciemsa.sigma.reclamos.application.BandejaReclamosService;
import com.ciemsa.sigma.reclamos.application.DecisionReclamoService;
import com.ciemsa.sigma.reclamos.application.ReclamoDetalle;
import com.ciemsa.sigma.reclamos.application.ReclamoPorRevisar;
import com.ciemsa.sigma.reclamos.domain.EstadoReclamo;
import com.ciemsa.sigma.shared.api.PageResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Bandeja «Reclamos por revisar» (HU-23, CU-23 paso 10): Operador y Jefatura. El Técnico y el
 * Encargado de stock reciben 403.
 */
@RestController
@RequestMapping("/api/v1/reclamos")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('OPERADOR','JEFATURA')")
class ReclamoController {

  private final BandejaReclamosService bandeja;
  private final DecisionReclamoService decisiones;

  /** Del que espera hace más tiempo al más nuevo, paginados. */
  @GetMapping
  PageResponse<ReclamoPorRevisar> listar(
      @RequestParam EstadoReclamo estado, @PageableDefault(size = 20) Pageable pageable) {
    return PageResponse.de(bandeja.listar(estado, pageable));
  }

  @GetMapping("/{idReclamo}")
  ReclamoDetalle detalle(@PathVariable Long idReclamo) {
    return bandeja.detalle(idReclamo);
  }

  /** La imagen con su tipo real. Caché solo del navegador, como las fotos del incidente. */
  @GetMapping("/{idReclamo}/fotos/{idFoto}")
  ResponseEntity<byte[]> foto(@PathVariable Long idReclamo, @PathVariable Long idFoto) {
    ArchivoFotoReclamo archivo = bandeja.foto(idReclamo, idFoto);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(archivo.tipo().mime()))
        .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
        .body(archivo.contenido());
  }

  /** Responde como el alta de un incidente, así la pantalla muestra el mismo resumen. */
  @PostMapping("/{idReclamo}/convertir")
  ResponseEntity<IncidenteResponse> convertir(
      @PathVariable Long idReclamo, @Valid @RequestBody ConvertirReclamoRequest req) {
    IncidenteResponse incidente =
        IncidenteResponse.de(decisiones.convertir(idReclamo, req.aComando()));
    return ResponseEntity.created(URI.create("/api/v1/incidentes/" + incidente.id()))
        .body(incidente);
  }

  @PostMapping("/{idReclamo}/descartar")
  ReclamoDetalle descartar(
      @PathVariable Long idReclamo, @Valid @RequestBody DescartarReclamoRequest req) {
    decisiones.descartar(idReclamo, req.motivo(), req.detalle());
    return bandeja.detalle(idReclamo);
  }
}
