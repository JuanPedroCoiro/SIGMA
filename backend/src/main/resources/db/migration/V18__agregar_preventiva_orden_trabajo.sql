-- =============================================================================
-- V18 — OTs preventivas (#134, HU-06). La preventiva no tiene incidente: guarda su
-- propia descripción del trabajo y la fecha prevista, que no se borra al liberarla
-- (a diferencia de fecha_ejecucion) y es la referencia para ordenar y planificar.
-- Las correctivas toman la descripción del incidente y no tienen fecha prevista.
-- =============================================================================
ALTER TABLE orden_trabajo
  ADD COLUMN descripcion    VARCHAR(2000),
    ADD COLUMN fecha_prevista DATE;

-- Preventivas que pudiera haber en una base de desarrollo
UPDATE orden_trabajo
SET descripcion    = 'Mantenimiento preventivo',
    fecha_prevista = coalesce(fecha_ejecucion, (creado_en AT TIME ZONE 'America/Montevideo')::DATE)
WHERE tipo = 'PREVENTIVA';

ALTER TABLE orden_trabajo
  ADD CONSTRAINT ck_orden_trabajo_preventiva_datos
    CHECK ((tipo = 'PREVENTIVA') = (descripcion IS NOT NULL AND fecha_prevista IS NOT NULL));

CREATE INDEX ix_orden_trabajo_fecha_prevista ON orden_trabajo (fecha_prevista);
