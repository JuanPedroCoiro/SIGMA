package com.ciemsa.sigma.ot.domain;

/**
 * Color de la instalación en el mapa (HU-11, CU-20, RF-3). Es derivado: no se guarda. Si la
 * instalación tiene varias fallas abiertas, gana la más grave en el orden de declaración.
 *
 * <p>Las fallas son las OTs correctivas en curso ({@link EstadoOT#EN_CURSO}) y los incidentes en
 * espera de un tercero. Las preventivas no son fallas. Una OT cerrada técnicamente tampoco: ya no
 * está abierta ({@link EstadoOT#estaAbierta()}) y, si la Jefatura la observa, vuelve a colorear.
 */
public enum ColorMapa {
  /** Alguna OT abierta con el plazo del SLA vencido. */
  ROJO,
  /** Alguna falla en curso dentro del plazo, incluso sin SLA definido. */
  AMARILLO,
  /** Solo fallas en espera de un tercero: incidente en espera u OT en pausa por un tercero. */
  GRIS,
  /** Sin fallas abiertas. */
  VERDE;

  /** El color según cuántas fallas hay en cada situación, con prioridad rojo > amarillo > gris. */
  public static ColorMapa de(long vencidas, long enPlazo, long enEspera) {
    if (vencidas > 0) return ROJO;
    if (enPlazo > 0) return AMARILLO;
    if (enEspera > 0) return GRIS;
    return VERDE;
  }
}
