package com.ciemsa.sigma.ot.api;

import com.ciemsa.sigma.ot.application.ArchivoVideo;
import com.ciemsa.sigma.ot.application.VideoIncidenteService;
import com.ciemsa.sigma.ot.application.VideoNuevo;
import java.io.IOException;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * El video de un incidente (#119). Lo suben los mismos que suben fotos del incidente (Operador y
 * Jefatura), al registrarlo o después. Lo ven los mismos que ven sus fotos: la regla la aplica el
 * servicio (AccesoOt).
 */
@RestController
@RequestMapping("/api/v1/incidentes/{idIncidente}/video")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('OPERADOR','JEFATURA')")
public class VideoIncidenteController {

  private final VideoIncidenteService videoIncidenteService;

  /** El video en el campo «video» (multipart). 201 con sus datos. */
  @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.CREATED)
  public VideoResponse subir(
      @PathVariable Long idIncidente, @RequestParam("video") MultipartFile video)
      throws IOException {
    return VideoResponse.de(
        videoIncidenteService.subir(
            idIncidente, new VideoNuevo(video.getOriginalFilename(), video.getBytes())));
  }

  /** Sus datos; 404 si el incidente no tiene video. */
  @GetMapping
  @PreAuthorize("hasAnyRole('TECNICO','OPERADOR','JEFATURA')")
  public VideoResponse datos(@PathVariable Long idIncidente) {
    return VideoResponse.de(videoIncidenteService.datos(idIncidente));
  }

  /**
   * El video con su tipo real. Con un Resource, Spring atiende {@code Range}: responde 206 con la
   * parte pedida, así se puede adelantar sin bajarlo entero, y nunca lo carga en memoria.
   */
  @GetMapping("/contenido")
  @PreAuthorize("hasAnyRole('TECNICO','OPERADOR','JEFATURA')")
  public ResponseEntity<Resource> contenido(@PathVariable Long idIncidente) {
    ArchivoVideo archivo = videoIncidenteService.archivo(idIncidente);
    return ResponseEntity.ok()
        .contentType(MediaType.parseMediaType(archivo.video().getTipo().mime()))
        .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate())
        .body(archivo.contenido());
  }
}
