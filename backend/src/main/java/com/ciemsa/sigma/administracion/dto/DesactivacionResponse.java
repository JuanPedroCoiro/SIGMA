package com.ciemsa.sigma.administracion.dto;

/**
 * Respuesta de desactivar un usuario (CU-13d). Si es un técnico, {@code cuadrilla} y {@code
 * otsAbiertas} avisan cuántas OTs asignadas, en proceso o en pausa tiene su cuadrilla, para que la
 * Jefatura reasigne si hace falta (3a), y {@code tecnicosActivos}, cuántos técnicos activos le
 * quedan: con cuadrillas de a dos, el riesgo real es que no quede ninguno (#61). Para los demás
 * roles, null y ceros.
 */
public record DesactivacionResponse(String cuadrilla, long otsAbiertas, long tecnicosActivos) {

  public static DesactivacionResponse sinAviso() {
    return new DesactivacionResponse(null, 0, 0);
  }
}
