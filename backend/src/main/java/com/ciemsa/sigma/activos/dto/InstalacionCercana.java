package com.ciemsa.sigma.activos.dto;

/** Una instalación activa y a cuántos metros está de la ubicación que se buscó (#184). */
public record InstalacionCercana(Long id, String codigo, String nombre, long metros) {}
