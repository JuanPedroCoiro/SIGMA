package com.ciemsa.sigma.reclamos.domain;

import java.time.Instant;

/**
 * Estados del reclamo con patrón State (CU-23, Anexo I.3.1), como {@code EstadoOT}: cada estado
 * sobreescribe solo las operaciones que admite; el resto lanza {@link
 * TransicionReclamoInvalidaException}. Es el único lugar donde se decide una transición.
 */
public enum EstadoReclamo {
  EN_CONVERSACION {
    @Override
    void cargarDatos(Runnable carga) {
      carga.run();
    }

    @Override
    void confirmar(Reclamo reclamo, Instant ahora) {
      reclamo.registrarConfirmacion(ahora);
      reclamo.cambiarEstado(POR_REVISAR);
    }

    /** 15 mensajes o 30 minutos sin respuesta (CU-23 *a): no llega al Operador. */
    @Override
    void abandonar(Reclamo reclamo, Instant ahora) {
      reclamo.cambiarEstado(ABANDONADO);
    }
  },
  POR_REVISAR {
    @Override
    void validarConversion() {
      // Solo desde acá se convierte.
    }

    @Override
    void convertir(Reclamo reclamo, Long idIncidente, Long idUsuario, Instant ahora) {
      reclamo.registrarConversion(idIncidente, idUsuario, ahora);
      reclamo.cambiarEstado(CONVERTIDO);
    }

    @Override
    void descartar(
        Reclamo reclamo, MotivoDescarte motivo, String detalle, Long idUsuario, Instant ahora) {
      reclamo.registrarDescarte(motivo, detalle, idUsuario, ahora);
      reclamo.cambiarEstado(DESCARTADO);
    }
  },
  CONVERTIDO,
  DESCARTADO,
  ABANDONADO;

  // Por defecto ninguna operación está permitida: cada estado habilita solo las suyas

  /** Los datos que da la persona y el paso de la conversación (#184). */
  void cargarDatos(Runnable carga) {
    throw new TransicionReclamoInvalidaException(this, "cargar datos en");
  }

  void confirmar(Reclamo reclamo, Instant ahora) {
    throw new TransicionReclamoInvalidaException(this, "confirmar");
  }

  void abandonar(Reclamo reclamo, Instant ahora) {
    throw new TransicionReclamoInvalidaException(this, "abandonar");
  }

  void convertir(Reclamo reclamo, Long idIncidente, Long idUsuario, Instant ahora) {
    throw new TransicionReclamoInvalidaException(this, "convertir");
  }

  void descartar(
      Reclamo reclamo, MotivoDescarte motivo, String detalle, Long idUsuario, Instant ahora) {
    throw new TransicionReclamoInvalidaException(this, "descartar");
  }

  void validarConversion() {
    throw new TransicionReclamoInvalidaException(this, "convertir");
  }
}
