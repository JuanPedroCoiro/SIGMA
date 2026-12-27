package com.ciemsa.sigma.reclamos.application;

/** Todo lo que el sistema le escribe a la persona en la conversación (#184), en un solo lugar. */
final class TextosConversacion {

  static final String BIENVENIDA =
      "Hola, soy el asistente automático de CIEMSA para avisar fallas en semáforos. Para entender"
          + " tus mensajes usamos un servicio externo de inteligencia artificial. Lo que mandes se"
          + " usa solo para atender el reclamo (Ley 18.331). No escribas datos personales, como tu"
          + " nombre, cédula o teléfono.";

  // --- Dónde ---
  static final String DONDE =
      "¿Dónde es? Escribí el código o el nombre del cruce, o mandame la ubicación.";
  static final String MAS_DATOS =
      "Encontré varios cruces. Dame un dato más, como la otra calle o el kilómetro.";
  static final String ELEGIR_INSTALACION = "¿Cuál de estos es?";
  static final String NO_ENCONTRADA =
      "No pude encontrar el cruce. Mandame la ubicación o, si no podés, escribí la dirección o una"
          + " referencia.";
  static final String DIRECCION_INSUFICIENTE =
      "Necesito un poco más: una calle, una ruta y kilómetro, o algo que se vea cerca.";
  static final String FUERA_DE_URUGUAY = "Esa ubicación está fuera de Uruguay.";
  static final String ELEGIR_CERCANA = "Estos son los cruces más cercanos. ¿Cuál es?";
  static final String SIN_CERCANAS =
      "No tengo cruces registrados cerca, pero ya guardé la ubicación.";
  static final String UBICACION_GUARDADA = "Guardé la ubicación.";

  // --- Qué pasó ---
  static final String QUE_PASO = "¿Qué pasó? Contame qué ves, por ejemplo: «está apagado».";
  static final String QUE_PASO_INSUFICIENTE =
      "No te entendí. Contame con palabras qué le pasa al semáforo.";

  // --- Fotos ---
  static final String FOTO = "Si querés, mandá hasta 3 fotos.";
  static final String FOTO_GUARDADA = "Guardé la foto.";
  static final String FOTO_NO_RECIBIDA = "No pude recibir la foto. Probá mandarla de nuevo.";
  static final String FOTO_GRANDE = "La foto pesa más de 10 MB.";
  static final String FOTO_NO_ES_IMAGEN = "Ese archivo no es una foto JPG, PNG ni WEBP.";
  static final String FOTOS_COMPLETAS = "Ya tengo 3 fotos, que es el máximo.";

  // --- Resumen y cierre ---
  static final String TOCAR_UN_BOTON = "Para enviarlo, tocá un botón.";
  static final String CORREGIR = "¿Qué querés cambiar?";
  static final String TOPE_DE_MENSAJES =
      "Llegamos al máximo de mensajes y el reclamo no se envió. Si querés, escribime y empezamos de"
          + " nuevo.";

  // --- Botones que ya no valen ---
  static final String NO_VIGENTE = "Esa opción ya no está vigente.";
  static final String NO_VIGENTE_SIN_CONVERSACION =
      NO_VIGENTE + " Si querés avisar una falla, escribime.";

  private TextosConversacion() {}

  static String otraFoto(long cantidad) {
    return "Recibí la foto (%d de 3). Podés mandar otra.".formatted(cantidad);
  }

  static String resumen(String donde, String quePaso, long fotos) {
    return "Revisá el reclamo:\nDónde: %s\nQué pasó: %s\nFotos: %s\n¿Lo envío?"
        .formatted(donde, quePaso, fotos == 0 ? "ninguna" : fotos);
  }

  static String confirmado(String numero) {
    return "Listo, tu reclamo es el %s. Lo va a revisar un operador. ¡Gracias por avisar!"
        .formatted(numero);
  }

  static String yaEnviado(String numero) {
    return "Ese reclamo ya se envió: es el %s.".formatted(numero);
  }

  static String cortesia(String numero) {
    return "¡De nada! Tu reclamo es el %s.".formatted(numero);
  }
}
