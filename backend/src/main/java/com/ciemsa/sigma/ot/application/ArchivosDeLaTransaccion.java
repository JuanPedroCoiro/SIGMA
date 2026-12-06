package com.ciemsa.sigma.ot.application;

import com.ciemsa.sigma.shared.archivos.AlmacenArchivos;
import java.util.ArrayList;
import java.util.List;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Archivos guardados dentro de una transacción. Si la transacción no se confirma (falla algo
 * después de guardarlos, o el commit), se borran: no quedan archivos sin su fila en la base (#102).
 * Se crea antes de guardar el primero, dentro de una transacción activa.
 */
final class ArchivosDeLaTransaccion {

  private final List<String> ubicaciones = new ArrayList<>();

  private ArchivosDeLaTransaccion(AlmacenArchivos almacenArchivos) {
    TransactionSynchronizationManager.registerSynchronization(
        new TransactionSynchronization() {
          @Override
          public void afterCompletion(int status) {
            if (status != STATUS_COMMITTED) {
              ubicaciones.forEach(almacenArchivos::borrar);
            }
          }
        });
  }

  static ArchivosDeLaTransaccion borrarSiVuelveAtras(AlmacenArchivos almacenArchivos) {
    return new ArchivosDeLaTransaccion(almacenArchivos);
  }

  /** Anota un archivo recién guardado, para borrarlo si la transacción vuelve atrás. */
  void anotar(String ubicacion) {
    ubicaciones.add(ubicacion);
  }
}
