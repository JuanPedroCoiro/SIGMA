package com.ciemsa.sigma.reclamos.api;

import com.ciemsa.sigma.reclamos.application.RespuestaSimulada;
import com.ciemsa.sigma.reclamos.application.SimuladorCanalService;
import com.ciemsa.sigma.reclamos.application.SimuladorCanalService.Envio;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Canal simulado (#183): manda mensajes como si fuera la persona y lee lo que le contestó SIGMA.
 * Para los tests y la demo sin teléfono. Existe solo con {@code sigma.canales.simulado.habilitado}
 * (variable SIGMA_CANAL_SIMULADO); Operador y Jefatura. El mensaje se procesa aparte: la respuesta
 * aparece en {@code /respuestas} un momento después.
 */
@RestController
@RequestMapping("/api/v1/canales/simulado")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('OPERADOR','JEFATURA')")
@ConditionalOnBooleanProperty("sigma.canales.simulado.habilitado")
public class CanalSimuladoController {

  private final SimuladorCanalService simulador;

  /** Texto, ubicación o botón. */
  @PostMapping(path = "/mensajes", consumes = MediaType.APPLICATION_JSON_VALUE)
  @ResponseStatus(HttpStatus.ACCEPTED)
  public MensajeSimuladoResponse enviar(@Valid @RequestBody EnviarMensajeSimuladoRequest request) {
    return respuesta(simulador.enviar(request.idChat(), request.idExterno(), request.contenido()));
  }

  /** Una foto, con una leyenda opcional. */
  @PostMapping(path = "/mensajes", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  @ResponseStatus(HttpStatus.ACCEPTED)
  public MensajeSimuladoResponse enviarFoto(
      @RequestParam String idChat,
      @RequestParam(required = false) String idExterno,
      @RequestParam MultipartFile foto,
      @RequestParam(required = false) String leyenda)
      throws IOException {
    return respuesta(simulador.enviarFoto(idChat, idExterno, foto.getBytes(), leyenda));
  }

  /** Lo que SIGMA le contestó al chat, del más viejo al más nuevo. */
  @GetMapping("/chats/{idChat}/respuestas")
  public List<RespuestaSimulada> respuestas(@PathVariable String idChat) {
    return simulador.respuestas(idChat);
  }

  /** Empieza de cero la conversación del chat en la demo. */
  @DeleteMapping("/chats/{idChat}/respuestas")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void borrarRespuestas(@PathVariable String idChat) {
    simulador.borrarRespuestas(idChat);
  }

  private static MensajeSimuladoResponse respuesta(Envio envio) {
    return new MensajeSimuladoResponse(envio.idExterno(), envio.repetido());
  }
}
