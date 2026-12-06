-- =============================================================================
-- V15 — Subir fotos de un incidente queda en la bitácora (#127): la acción FOTOS_AGREGADAS
-- sobre el incidente, con la cantidad y los ids de las fotos. Se audita cada subida, también la
-- que sigue al registro, porque el frontend sube las fotos en un pedido aparte.
-- =============================================================================
ALTER TABLE registro_auditoria
DROP CONSTRAINT ck_registro_auditoria_accion;

ALTER TABLE registro_auditoria
  ADD CONSTRAINT ck_registro_auditoria_accion
    CHECK (accion IN ('REGISTRO', 'CIERRE_SIN_OT', 'FOTOS_AGREGADAS', 'GENERACION',
                      'CAMBIO_ESTADO', 'ASIGNACION', 'REASIGNACION', 'PAUSA', 'REANUDACION',
                      'LIBERACION', 'OBSERVACION', 'ANULACION', 'ALTA', 'MODIFICACION',
                      'RESTABLECIMIENTO_CONTRASENA', 'DESACTIVACION',
                      'ACTIVACION', 'CAMBIO_CUADRILLA'));
