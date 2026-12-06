-- =============================================================================
-- V16 — Una sola OT por incidente (#58). Hasta ahora lo garantizaban el estado del incidente y el
-- control de versión; ahora también la base. Las preventivas no tienen incidente: los NULL no
-- chocan con UNIQUE. El índice único reemplaza al índice común de V6.
-- =============================================================================
DROP INDEX ix_orden_trabajo_incidente;

ALTER TABLE orden_trabajo
  ADD CONSTRAINT uq_orden_trabajo_id_incidente UNIQUE (id_incidente);
