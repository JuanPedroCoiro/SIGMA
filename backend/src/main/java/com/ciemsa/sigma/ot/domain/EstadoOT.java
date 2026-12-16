package com.ciemsa.sigma.ot.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Estados de la OT con patrón State (Fig. 18): cada estado sobreescribe solo las operaciones que
 * admite; el resto lanza {@link TransicionInvalidaException}. Es el único lugar donde se decide una
 * transición. El vencimiento del SLA no es un estado: lo calcula {@link
 * OrdenTrabajo#estaVencida(Instant)}.
 */
public enum EstadoOT {
  PENDIENTE {
    @Override
    void asignar(OrdenTrabajo ot, Long idCuadrilla, LocalDate fechaEjecucion, Instant ahora) {
      ot.registrarAsignacion(idCuadrilla, fechaEjecucion, ahora); // asignar
      ot.cambiarEstado(ASIGNADA, ahora);
    }

    /** Un técnico toma la OT para su cuadrilla (HU-20): solo si nadie la tiene. */
    @Override
    void tomar(OrdenTrabajo ot, Long idCuadrilla, LocalDate hoy, Instant ahora) {
      ot.registrarAsignacion(idCuadrilla, hoy, ahora);
      ot.cambiarEstado(ASIGNADA, ahora);
    }

    @Override
    void pausar(
        OrdenTrabajo ot, MotivoPausa motivo, String detalle, Long idUsuario, Instant ahora) {
      pasarAPausa(ot, motivo, detalle, idUsuario, ahora);
    }

    @Override
    void anular(OrdenTrabajo ot, String motivo, Long idUsuario, Instant ahora) {
      pasarAAnulada(ot, motivo, ahora);
    }
  },
  ASIGNADA {
    @Override
    void asignar(OrdenTrabajo ot, Long idCuadrilla, LocalDate fechaEjecucion, Instant ahora) {
      ot.registrarAsignacion(idCuadrilla, fechaEjecucion, ahora); // reasignar
    }

    @Override
    void liberar(OrdenTrabajo ot, Instant ahora) {
      pasarALiberada(ot, ahora);
    }

    @Override
    void iniciar(OrdenTrabajo ot, Instant ahora) {
      ot.registrarInicio(ahora);
      ot.cambiarEstado(EN_PROCESO, ahora);
    }

    @Override
    void pausar(
        OrdenTrabajo ot, MotivoPausa motivo, String detalle, Long idUsuario, Instant ahora) {
      pasarAPausa(ot, motivo, detalle, idUsuario, ahora);
    }

    @Override
    void anular(OrdenTrabajo ot, String motivo, Long idUsuario, Instant ahora) {
      pasarAAnulada(ot, motivo, ahora);
    }
  },
  EN_PROCESO {
    @Override
    void liberar(OrdenTrabajo ot, Instant ahora) {
      pasarALiberada(ot, ahora); // la cuadrilla suelta una OT empezada y la sigue otra
    }

    @Override
    void pausar(
        OrdenTrabajo ot, MotivoPausa motivo, String detalle, Long idUsuario, Instant ahora) {
      pasarAPausa(ot, motivo, detalle, idUsuario, ahora);
    }

    @Override
    void cerrarTecnicamente(
        OrdenTrabajo ot, CierreTecnico cierre, UUID idOperacion, Instant ahora) {
      ot.registrarCierre(cierre, idOperacion, ahora);
      ot.cambiarEstado(CERRADA_TECNICA, ahora);
    }
  },
  EN_PAUSA {
    /** Vuelve al estado anterior; si la pausa fue por un tercero, el SLA arranca de nuevo. */
    @Override
    void reanudar(OrdenTrabajo ot, Long idUsuario, Instant ahora) {
      EstadoOT anterior = ot.getEstadoAnteriorPausa();
      ot.cerrarPausa(idUsuario, ahora, true);
      ot.cambiarEstado(anterior, ahora);
    }

    /**
     * Solo si la OT no había empezado: por ejemplo, el tercero resolvió y ya no hace falta. Cierra
     * la pausa abierta con quien anula.
     */
    @Override
    void anular(OrdenTrabajo ot, String motivo, Long idUsuario, Instant ahora) {
      EstadoOT anterior = ot.getEstadoAnteriorPausa();
      if (anterior != PENDIENTE && anterior != ASIGNADA) {
        throw new TransicionInvalidaException(this, "anular");
      }
      ot.registrarAnulacion(motivo, ahora); // valida el motivo antes de tocar la pausa
      ot.cerrarPausa(idUsuario, ahora, false);
      ot.cambiarEstado(ANULADA, ahora);
    }
  },
  CERRADA_TECNICA {
    @Override
    void validar(OrdenTrabajo ot, String motivoSinVerificacion, Instant ahora) {
      ot.registrarValidacion(motivoSinVerificacion, ahora);
      ot.cambiarEstado(VALIDADA, ahora);
    }

    /** Vuelve a la misma cuadrilla (CU-5 4a); el motivo se valida antes de cambiar el estado. */
    @Override
    void observar(OrdenTrabajo ot, String motivo, Instant ahora) {
      ot.registrarObservacion(motivo, ahora);
      ot.cambiarEstado(ASIGNADA, ahora);
    }

    /** CU-5 3b. «No comunica» vuelve a la misma cuadrilla, como una observación. */
    @Override
    void verificar(
        OrdenTrabajo ot, ResultadoVerificacion resultado, String comentario, Instant ahora) {
      ot.registrarVerificacion(resultado, comentario, ahora);
      if (resultado == ResultadoVerificacion.NO_COMUNICA) {
        ot.registrarObservacion(ot.motivoNoComunica(), ahora);
        ot.cambiarEstado(ASIGNADA, ahora);
      }
    }

    @Override
    public boolean estaAbierta() {
      return false;
    }
  },
  VALIDADA {
    @Override
    public boolean estaAbierta() {
      return false;
    }
  },
  /**
   * Estado final: no admite ninguna operación, así que nada vuelve a modificar la fila y su {@code
   * modificado_en} es la fecha de anulación (historial de la instalación, HU-10; lo verifica
   * AnulacionFechaTest). Si alguna operación llegara a tocar una anulada, hace falta {@code
   * anulada_en} con su migración.
   */
  ANULADA {
    @Override
    public boolean estaAbierta() {
      return false;
    }
  };

  /**
   * Las abiertas, que todavía requieren acción: el tablero de pendientes (CU-9) y las OTs en curso
   * de la ficha de la instalación (HU-10). Son las que {@link #estaAbierta()} da por abiertas.
   */
  public static final List<EstadoOT> EN_CURSO = List.of(PENDIENTE, ASIGNADA, EN_PROCESO, EN_PAUSA);

  /** Las que ya no están en curso: el historial de la instalación (HU-10, CU-8). */
  public static final List<EstadoOT> ESTADOS_HISTORIAL =
      List.of(CERRADA_TECNICA, VALIDADA, ANULADA);

  /** Si la OT sigue pendiente de resolución: solo una OT abierta puede vencer. */
  public boolean estaAbierta() {
    return true;
  }

  // Por defecto ninguna operación está permitida: cada estado habilita solo las suyas

  void asignar(OrdenTrabajo ot, Long idCuadrilla, LocalDate fechaEjecucion, Instant ahora) {
    throw new TransicionInvalidaException(this, "asignar");
  }

  /**
   * Solo PENDIENTE la admite. No se reutiliza asignar porque desde ASIGNADA reasigna: un segundo
   * técnico que toma al mismo tiempo le quitaría la OT al primero.
   */
  void tomar(OrdenTrabajo ot, Long idCuadrilla, LocalDate hoy, Instant ahora) {
    throw new TransicionInvalidaException(this, "tomar");
  }

  void liberar(OrdenTrabajo ot, Instant ahora) {
    throw new TransicionInvalidaException(this, "liberar");
  }

  void iniciar(OrdenTrabajo ot, Instant ahora) {
    throw new TransicionInvalidaException(this, "iniciar");
  }

  void pausar(OrdenTrabajo ot, MotivoPausa motivo, String detalle, Long idUsuario, Instant ahora) {
    throw new TransicionInvalidaException(this, "pausar");
  }

  void reanudar(OrdenTrabajo ot, Long idUsuario, Instant ahora) {
    throw new TransicionInvalidaException(this, "reanudar");
  }

  void cerrarTecnicamente(OrdenTrabajo ot, CierreTecnico cierre, UUID idOperacion, Instant ahora) {
    throw new TransicionInvalidaException(this, "cerrar");
  }

  void validar(OrdenTrabajo ot, String motivoSinVerificacion, Instant ahora) {
    throw new TransicionInvalidaException(this, "validar");
  }

  void observar(OrdenTrabajo ot, String motivo, Instant ahora) {
    throw new TransicionInvalidaException(this, "observar");
  }

  void verificar(
      OrdenTrabajo ot, ResultadoVerificacion resultado, String comentario, Instant ahora) {
    throw new TransicionInvalidaException(this, "verificar");
  }

  void anular(OrdenTrabajo ot, String motivo, Long idUsuario, Instant ahora) {
    throw new TransicionInvalidaException(this, "anular");
  }

  private static void pasarAPausa(
      OrdenTrabajo ot, MotivoPausa motivo, String detalle, Long idUsuario, Instant ahora) {
    ot.abrirPausa(motivo, detalle, idUsuario, ahora);
    ot.cambiarEstado(EN_PAUSA, ahora);
  }

  private static void pasarALiberada(OrdenTrabajo ot, Instant ahora) {
    ot.quitarCuadrilla(ahora);
    ot.cambiarEstado(PENDIENTE, ahora);
  }

  private static void pasarAAnulada(OrdenTrabajo ot, String motivo, Instant ahora) {
    ot.registrarAnulacion(motivo, ahora);
    ot.cambiarEstado(ANULADA, ahora);
  }
}
