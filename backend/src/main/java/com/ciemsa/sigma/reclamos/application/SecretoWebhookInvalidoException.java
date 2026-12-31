package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.shared.domain.NoAutenticadoException;

/** El pedido al webhook no trae el secreto de Telegram, o trae otro (401): no se procesa nada. */
public class SecretoWebhookInvalidoException extends NoAutenticadoException {

  public SecretoWebhookInvalidoException() {
    super("secreto-webhook", "El pedido no viene de Telegram.");
  }
}
