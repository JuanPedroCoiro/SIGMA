package com.ciemsa.sigma.reclamos.api;

/** El id con el que entró el mensaje, para repetirlo a propósito, y si ya se había recibido. */
public record MensajeSimuladoResponse(String idExterno, boolean repetido) {}
