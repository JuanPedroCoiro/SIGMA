package com.ciemsa.sigma.ot.domain;

import java.time.Instant;

/** Se subió el video de un incidente (#119): al registrarlo o después. */
public record VideoIncidenteAgregado(
    Long idIncidente, Long idVideo, Long idUsuario, Instant ocurridoEn) {}
