package com.ciemsa.sigma.ot.infrastructure;

import com.ciemsa.sigma.ot.domain.Incidente;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IncidenteRepository extends JpaRepository<Incidente, Long> {

  /**
   * El incidente con la fila bloqueada hasta el fin de la transacción: dos subidas de fotos a la
   * vez cuentan una después de la otra y no pasan el tope (#102).
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select i from Incidente i where i.id = :id")
  Optional<Incidente> findConBloqueoById(@Param("id") Long id);
}
