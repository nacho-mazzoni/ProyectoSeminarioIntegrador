package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.Rol;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RolRepository extends JpaRepository<Rol, Long> {

    /** Role ids change from one database to another: always look a role up by name. */
    Optional<Rol> findByNombreRolIgnoreCase(String nombreRol);
}
