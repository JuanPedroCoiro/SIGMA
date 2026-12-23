package com.ciemsa.sigma.reclamos.domain;

import java.util.Set;

/**
 * Qué se le está preguntando a la persona (CU-23 pasos 3 a 8) y qué botones valen en ese momento.
 * Cuál es el paso siguiente lo decide {@link Reclamo#avanzar}: el primer dato que falta.
 */
public enum PasoConversacion {
  /** El código o el nombre de la instalación, o la ubicación. */
  DONDE,
  /** Hay entre 2 y 5 instalaciones que coinciden con lo que escribió. */
  ELEGIR_INSTALACION(AccionBoton.INSTALACION, AccionBoton.NINGUNA),
  /** No se encontró la instalación: la ubicación o una dirección escrita (CU-23 3a). */
  UBICACION,
  /** Las activas más cercanas a la ubicación que mandó. */
  ELEGIR_CERCANA(AccionBoton.INSTALACION, AccionBoton.NINGUNA),
  QUE_PASO,
  FOTO(AccionBoton.SIN_FOTO, AccionBoton.LISTO),
  RESUMEN(AccionBoton.ENVIAR, AccionBoton.CORREGIR),
  CORREGIR(AccionBoton.CORREGIR_DONDE, AccionBoton.CORREGIR_QUE_PASO, AccionBoton.CORREGIR_FOTOS);

  private final Set<AccionBoton> acciones;

  PasoConversacion(AccionBoton... acciones) {
    this.acciones = Set.of(acciones);
  }

  public boolean admite(AccionBoton accion) {
    return acciones.contains(accion);
  }

  /** Todavía se está averiguando dónde es. */
  public boolean esDelLugar() {
    return this == DONDE
        || this == ELEGIR_INSTALACION
        || this == UBICACION
        || this == ELEGIR_CERCANA;
  }
}
