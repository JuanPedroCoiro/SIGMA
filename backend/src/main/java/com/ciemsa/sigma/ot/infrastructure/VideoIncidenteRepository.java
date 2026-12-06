package com.ciemsa.sigma.ot.infrastructure;

import com.ciemsa.sigma.ot.domain.VideoIncidente;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VideoIncidenteRepository extends JpaRepository<VideoIncidente, Long> {

  Optional<VideoIncidente> findByIdIncidente(Long idIncidente);

  boolean existsByIdIncidente(Long idIncidente);
}
