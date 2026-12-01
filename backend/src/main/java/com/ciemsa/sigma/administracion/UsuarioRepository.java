package com.ciemsa.sigma.administracion;

import com.ciemsa.sigma.shared.seguridad.Rol;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** El correo que reciben estas consultas tiene que venir normalizado (Usuario.normalizarCorreo). */
public interface UsuarioRepository
    extends JpaRepository<Usuario, Long>, JpaSpecificationExecutor<Usuario> {

  Optional<Usuario> findByCorreo(String correo);

  /**
   * Para contar los intentos de ingreso (CU-12 4c): bloquea la fila, así dos intentos simultáneos
   * del mismo usuario se esperan y cuentan los dos, en lugar de chocar por la versión (#58).
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select u from Usuario u where u.correo = :correo")
  Optional<Usuario> findConBloqueoByCorreo(@Param("correo") String correo);

  /** Como {@link #findConBloqueoByCorreo}, para el ingreso correcto (#58). */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select u from Usuario u where u.id = :id")
  Optional<Usuario> findConBloqueoById(@Param("id") Long id);

  boolean existsByCorreo(String correo);

  boolean existsByCorreoAndIdNot(String correo, Long id);

  long countByRolAndActivoTrue(Rol rol);

  /**
   * Técnicos activos de una cuadrilla: mientras tenga alguno no se puede desactivar, y al
   * desactivar un técnico se avisa cuántos le quedan (#61).
   */
  long countByCuadrillaIdAndRolAndActivoTrue(Long idCuadrilla, Rol rol);

  /** Listado de CU-13c con filtros: trae la cuadrilla en la misma consulta para evitar N+1. */
  @Override
  @EntityGraph(attributePaths = "cuadrilla")
  Page<Usuario> findAll(Specification<Usuario> filtro, Pageable pageable);
}
