package com.ciemsa.sigma.shared.archivos;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class ArchivosDeLaTransaccionTest {

  private final AlmacenArchivos almacen = mock(AlmacenArchivos.class);

  @BeforeEach
  void setUp() {
    TransactionSynchronizationManager.initSynchronization();
  }

  @AfterEach
  void tearDown() {
    TransactionSynchronizationManager.clearSynchronization();
  }

  @Test
  void borrarSiVuelveAtras_soloSiNoSeConfirma() {
    ArchivosDeLaTransaccion.borrarSiVuelveAtras(almacen).anotar("ab/foto.jpg");

    terminar(TransactionSynchronization.STATUS_COMMITTED);
    verifyNoInteractions(almacen);
    terminar(TransactionSynchronization.STATUS_ROLLED_BACK);
    verify(almacen).borrar("ab/foto.jpg");
  }

  @Test
  void borrarAlConfirmar_soloSiSeConfirma() {
    ArchivosDeLaTransaccion.borrarAlConfirmar(almacen, List.of("ab/foto.jpg"));

    terminar(TransactionSynchronization.STATUS_ROLLED_BACK);
    verifyNoInteractions(almacen);
    terminar(TransactionSynchronization.STATUS_COMMITTED);
    verify(almacen).borrar("ab/foto.jpg");
  }

  private static void terminar(int status) {
    TransactionSynchronizationManager.getSynchronizations()
        .forEach(sincronizacion -> sincronizacion.afterCompletion(status));
  }
}
