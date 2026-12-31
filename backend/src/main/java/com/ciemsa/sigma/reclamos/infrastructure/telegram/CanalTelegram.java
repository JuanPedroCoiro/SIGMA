package com.ciemsa.sigma.reclamos.infrastructure.telegram;

import com.ciemsa.sigma.reclamos.domain.CanalMensajeria;
import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.BotonElegido;
import com.ciemsa.sigma.reclamos.domain.ContenidoMensaje.Foto;
import com.ciemsa.sigma.reclamos.domain.FotoRecibida;
import com.ciemsa.sigma.reclamos.domain.Opcion;
import com.ciemsa.sigma.shared.domain.ReglaNegocioException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Adaptador de Telegram del puerto {@link CanalMensajeria} (#183, RF-31). */
public class CanalTelegram implements CanalMensajeria {

  /** Lo más largo que Telegram acepta en un mensaje. */
  static final int LARGO_TEXTO = 4096;

  /** Telegram devuelve el valor del botón en callback_data, de 1 a 64 bytes. */
  static final int BYTES_VALOR_BOTON = 64;

  static final String BOTON_UBICACION = "Mandar mi ubicación";

  private final ClienteTelegram cliente;
  private final long tamanioMaximoFoto;

  public CanalTelegram(ClienteTelegram cliente, long tamanioMaximoFoto) {
    this.cliente = cliente;
    this.tamanioMaximoFoto = tamanioMaximoFoto;
  }

  @Override
  public CanalReclamo canal() {
    return CanalReclamo.TELEGRAM;
  }

  @Override
  public void enviarTexto(String idChat, String texto) {
    cliente.sendMessage(mensaje(idChat, texto));
  }

  /** Un botón por fila, para que las etiquetas largas (instalaciones) se lean enteras. */
  @Override
  public void enviarOpciones(String idChat, String texto, List<Opcion> opciones) {
    List<List<Map<String, String>>> filas =
        opciones.stream()
            .map(
                opcion ->
                    List.of(
                        Map.of("text", opcion.etiqueta(), "callback_data", valor(opcion.valor()))))
            .toList();
    Map<String, Object> cuerpo = mensaje(idChat, texto);
    cuerpo.put("reply_markup", Map.of("inline_keyboard", filas));
    cliente.sendMessage(cuerpo);
  }

  /** Un teclado con un único botón que comparte la ubicación, y desaparece al usarlo. */
  @Override
  public void pedirUbicacion(String idChat, String texto) {
    Map<String, Object> cuerpo = mensaje(idChat, texto);
    cuerpo.put(
        "reply_markup",
        Map.of(
            "keyboard",
            List.of(List.of(Map.of("text", BOTON_UBICACION, "request_location", true))),
            "one_time_keyboard",
            true,
            "resize_keyboard",
            true));
    cliente.sendMessage(cuerpo);
  }

  /** getFile y descarga, con el tope de 10 MB; el tipo sale de los bytes, nunca de Telegram. */
  @Override
  public FotoRecibida descargarFoto(Foto foto) {
    ClienteTelegram.ArchivoTelegram archivo = cliente.getFile(foto.idArchivo());
    return FotoRecibida.de(cliente.descargar(archivo, tamanioMaximoFoto), tamanioMaximoFoto);
  }

  /** answerCallbackQuery: si no, Telegram deja el botón «cargando» en el teléfono. */
  @Override
  public void confirmarEleccion(BotonElegido boton) {
    if (boton.idConfirmacion() != null) {
      cliente.answerCallbackQuery(boton.idConfirmacion());
    }
  }

  private static Map<String, Object> mensaje(String idChat, String texto) {
    Map<String, Object> cuerpo = new LinkedHashMap<>();
    cuerpo.put("chat_id", idChat);
    cuerpo.put("text", texto.length() <= LARGO_TEXTO ? texto : texto.substring(0, LARGO_TEXTO));
    return cuerpo;
  }

  private static String valor(String valor) {
    if (valor.getBytes(StandardCharsets.UTF_8).length > BYTES_VALOR_BOTON) {
      throw new ReglaNegocioException(
          "El valor de un botón de Telegram no puede pasar de " + BYTES_VALOR_BOTON + " bytes.");
    }
    return valor;
  }
}
