package com.ciemsa.sigma.ot.domain;

/** El nombre con que se sube un archivo, solo para mostrar: se guarda con otro (#71, #119). */
public final class NombreArchivo {

  public static final int LARGO_MAXIMO = 255;

  private NombreArchivo() {}

  /** Solo el nombre, sin carpetas, y hasta 255 caracteres; si no vino, {@code porDefecto}. */
  public static String limpiar(String nombre, String porDefecto) {
    if (nombre == null) {
      return porDefecto;
    }
    int barra = Math.max(nombre.lastIndexOf('/'), nombre.lastIndexOf('\\'));
    String soloNombre = nombre.substring(barra + 1).strip();
    if (soloNombre.isEmpty()) {
      return porDefecto;
    }
    return soloNombre.length() > LARGO_MAXIMO ? soloNombre.substring(0, LARGO_MAXIMO) : soloNombre;
  }
}
