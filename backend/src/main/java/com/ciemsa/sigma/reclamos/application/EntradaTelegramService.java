package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.reclamos.infrastructure.telegram.NormalizadorTelegram;
import com.ciemsa.sigma.reclamos.infrastructure.telegram.ResultadoUpdate;
import com.ciemsa.sigma.reclamos.infrastructure.telegram.ResultadoUpdate.Ignorado;
import com.ciemsa.sigma.reclamos.infrastructure.telegram.ResultadoUpdate.Mensaje;
import com.ciemsa.sigma.reclamos.infrastructure.telegram.ResultadoUpdate.NoEntendido;
import com.ciemsa.sigma.reclamos.infrastructure.telegram.VerificadorSecretoTelegram;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Service;

/**
 * Entrada de los updates de Telegram (#183), en el hilo del pedido: verifica el secreto, normaliza
 * el update y lo pasa al camino común de los canales. Es el único lugar de la aplicación que nombra
 * a Telegram; la conversación recibe el mensaje ya normalizado.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnBooleanProperty("sigma.canales.telegram.habilitado")
public class EntradaTelegramService {

  private final VerificadorSecretoTelegram verificador;
  private final NormalizadorTelegram normalizador;
  private final RecepcionMensajesService recepcion;

  /** Antes de leer el cuerpo: sin el secreto correcto no se procesa nada (401). */
  public void verificarSecreto(String header) {
    if (!verificador.esValido(header)) {
      log.warn("Pedido al webhook de Telegram sin el secreto correcto: se rechaza");
      throw new SecretoWebhookInvalidoException();
    }
  }

  /** Un update que no se entiende o que no se usa termina acá: el webhook responde 200 igual. */
  public void recibir(String cuerpo) {
    ResultadoUpdate resultado = normalizador.normalizar(cuerpo);
    switch (resultado) {
      case Mensaje(var mensaje) -> recepcion.aceptar(mensaje);
      case Ignorado(var motivo) -> log.debug("Update de Telegram ignorado: {}", motivo);
      case NoEntendido(var motivo) -> log.warn("Update de Telegram que no se entiende: {}", motivo);
    }
  }
}
