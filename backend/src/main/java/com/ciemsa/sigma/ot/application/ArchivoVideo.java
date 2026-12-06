package com.ciemsa.sigma.ot.application;

import com.ciemsa.sigma.ot.domain.VideoIncidente;
import org.springframework.core.io.Resource;

/** El video con su contenido como recurso: se lee de a partes, sin cargarlo en memoria. */
public record ArchivoVideo(VideoIncidente video, Resource contenido) {}
