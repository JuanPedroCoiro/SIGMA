package com.ciemsa.sigma.shared.archivos;

import java.util.ArrayList;
import java.util.List;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Archivos guardados dentro de una transacción. Si la transacción no se confirma (falla algo
 * después de guardarlos, o el commit), se borran: no quedan archivos sin su fila en la base (#102).
 * Se crea antes de guardar el primero, dentro de una transacción activa.
 */
public final class ArchivosDeLaTransaccion {

  private final List<String> ubicaciones = new ArrayList<>();

  private ArchivosDeLaTransaccion(AlmacenArchivos almacenArchivos) {
    alTerminar(
        confirmada -> {
          if (!confirmada) {
            ubicaciones.forEach(almacenArchivos::borrar);
          }
        });
  }

  public static ArchivosDeLaTransaccion borrarSiVuelveAtras(AlmacenArchivos almacenArchivos) {
    return new ArchivosDeLaTransaccion(almacenArchivos);
  }

  /**
   * Al revés: borra los archivos de filas que se eliminan en esta transacción, recién cuando se
   * confirma. Si vuelve atrás, las filas siguen y sus archivos también.
   */
  public static void borrarAlConfirmar(AlmacenArchivos almacenArchivos, List<String> ubicaciones) {
    List<String> aBorrar = List.copyOf(ubicaciones);
    alTerminar(
        confirmada -> {
          if (confirmada) {
            aBorrar.forEach(almacenArchivos::borrar);
          }
        });
  }

  /** Anota un archivo recién guardado, para borrarlo si la transacción vuelve atrás. */
  public void anotar(String ubicacion) {
    ubicaciones.add(ubicacion);
  }

  private interface AlTerminar {
    void terminar(boolean confirmada);
  }

  private static void alTerminar(AlTerminar accion) {
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCompletion(int status) {
            accion.terminar(status == STATUS_COMMITTED);
          }
        });
  }
}
