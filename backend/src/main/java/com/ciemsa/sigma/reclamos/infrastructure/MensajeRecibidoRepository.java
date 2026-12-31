package com.ciemsa.sigma.reclamos.infrastructure;

import com.ciemsa.sigma.reclamos.domain.CanalReclamo;
import com.ciemsa.sigma.reclamos.domain.MensajeRecibido;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

/** Cada método corre en su propia transacción corta: se llama desde el hilo del pedido. */
public interface MensajeRecibidoRepository extends JpaRepository<MensajeRecibido, Long> {

  /**
   * Marca el mensaje como recibido: 1 si es nuevo, 0 si ya estaba. Con dos pedidos simultáneos, el
   * segundo espera en el índice único hasta que el primero hace commit y devuelve 0, sin error.
   */
  @Modifying
  @Transactional
  @Query(
      value =
          """
          insert into mensaje_recibido (canal, id_externo, recibido_en, creado_en, modificado_en)
          values (:canal, :idExterno, :ahora, :ahora, :ahora)
          on conflict (canal, id_externo) do nothing
          """,
      nativeQuery = true)
  int registrarSiEsNuevo(
      @Param("canal") String canal,
      @Param("idExterno") String idExterno,
      @Param("ahora") Instant ahora);

  /** Deshace la marca de un mensaje que no se pudo encolar, para que el canal lo reintente. */
  @Modifying
  @Transactional
  @Query("delete from MensajeRecibido m where m.canal = :canal and m.idExterno = :idExterno")
  int borrar(@Param("canal") CanalReclamo canal, @Param("idExterno") String idExterno);

  @Modifying
  @Transactional
  @Query("delete from MensajeRecibido m where m.recibidoEn < :limite")
  int borrarRecibidosAntesDe(@Param("limite") Instant limite);

  boolean existsByCanalAndIdExterno(CanalReclamo canal, String idExterno);

  long countByCanalAndIdExterno(CanalReclamo canal, String idExterno);
}
