package com.ciemsa.sigma.reclamos.application;

import com.ciemsa.sigma.shared.archivos.TipoImagen;

/** Una foto del reclamo con su contenido, para devolver la imagen. */
public record ArchivoFotoReclamo(TipoImagen tipo, byte[] contenido) {}
