package com.ciemsa.sigma.ot.domain;

import java.time.Instant;
import java.util.List;

/**
 * Se subieron fotos a un incidente (#127): al registrarlo o después (#85). {@code idsAdjunto}, las
 * fotos de esta subida, en el orden en que se guardaron.
 */
public record FotosIncidenteAgregadas(
    Long idIncidente, List<Long> idsAdjunto, Long idUsuario, Instant ocurridoEn) {}
