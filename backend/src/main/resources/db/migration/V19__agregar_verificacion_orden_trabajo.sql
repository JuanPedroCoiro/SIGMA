-- =============================================================================
-- V19 — Verificación remota del Operador antes de validar (#140, HU-09, CU-5 3b).
--
-- Después del cierre técnico, el Operador (o la Jefatura) confirma desde el centro de monitoreo
-- si el cruce volvió a comunicar. La OT guarda la verificación del último cierre: al volver a
-- cerrarse se borra. «No comunica» devuelve la OT a Asignada, a la misma cuadrilla, como una
-- observación. Si no hay una verificación «comunica», la Jefatura valida igual indicando el
-- motivo (motivo_sin_verificacion). El historial de verificaciones queda en la bitácora
-- (VERIFICACION).
-- =============================================================================
ALTER TABLE orden_trabajo
  ADD COLUMN resultado_verificacion  VARCHAR(20),
    ADD COLUMN comentario_verificacion VARCHAR(500),
    ADD COLUMN verificada_en           TIMESTAMPTZ,
    ADD COLUMN motivo_sin_verificacion VARCHAR(500);

ALTER TABLE orden_trabajo
  ADD CONSTRAINT ck_orden_trabajo_resultado_verificacion
    CHECK (resultado_verificacion IN ('COMUNICA', 'NO_COMUNICA')),
    ADD CONSTRAINT ck_orden_trabajo_verificacion
        CHECK ((resultado_verificacion IS NULL) = (verificada_en IS NULL)
               AND (comentario_verificacion IS NULL OR resultado_verificacion IS NOT NULL)),
    ADD CONSTRAINT ck_orden_trabajo_sin_verificacion
        CHECK (motivo_sin_verificacion IS NULL OR estado = 'VALIDADA');

-- Bitácora: la verificación con su resultado y comentario.
ALTER TABLE registro_auditoria
DROP CONSTRAINT ck_registro_auditoria_accion;

ALTER TABLE registro_auditoria
  ADD CONSTRAINT ck_registro_auditoria_accion
    CHECK (accion IN ('REGISTRO', 'CIERRE_SIN_OT', 'FOTOS_AGREGADAS', 'VIDEO_AGREGADO',
                      'GENERACION', 'CAMBIO_ESTADO', 'ASIGNACION', 'REASIGNACION', 'PAUSA',
                      'REANUDACION', 'LIBERACION', 'OBSERVACION', 'VERIFICACION', 'ANULACION',
                      'ALTA', 'MODIFICACION', 'RESTABLECIMIENTO_CONTRASENA', 'DESACTIVACION',
                      'ACTIVACION', 'CAMBIO_CUADRILLA'));
