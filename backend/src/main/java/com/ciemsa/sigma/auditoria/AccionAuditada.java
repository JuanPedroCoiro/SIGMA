package com.ciemsa.sigma.auditoria;

/** Qué acción se registró (ck_registro_auditoria_accion). Una nueva suma su valor en la base. */
public enum AccionAuditada {
  // Incidente
  REGISTRO,
  CIERRE_SIN_OT,
  FOTOS_AGREGADAS,
  VIDEO_AGREGADO,
  // Orden de trabajo
  GENERACION,
  CAMBIO_ESTADO,
  ASIGNACION,
  REASIGNACION,
  PAUSA,
  REANUDACION,
  LIBERACION,
  OBSERVACION,
  VERIFICACION,
  ANULACION,
  // Usuario y cuadrilla
  ALTA,
  MODIFICACION,
  RESTABLECIMIENTO_CONTRASENA,
  DESACTIVACION,
  ACTIVACION,
  // Usuario: el técnico se cambia de cuadrilla (HU-20)
  CAMBIO_CUADRILLA,
  // Reclamo (CU-23)
  RECEPCION,
  CONVERSION,
  DESCARTE
}
