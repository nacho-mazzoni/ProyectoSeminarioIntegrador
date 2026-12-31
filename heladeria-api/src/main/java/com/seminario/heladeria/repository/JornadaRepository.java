package com.seminario.heladeria.repository;

import com.seminario.heladeria.entity.Jornada;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface JornadaRepository extends JpaRepository<Jornada, Long> {

    /** The person's open period (there is at most one: unique partial index). */
    Optional<Jornada> findFirstByUsuarioIdUsuarioAndSalidaIsNull(Long idUsuario);

    /** Opens a period unless the person already has one open (then 0, and nothing changes). */
    @Modifying(flushAutomatically = true)
    @Query(value = "INSERT INTO jornada (id_usuario, entrada) VALUES (:idUsuario, :ahora) "
            + "ON CONFLICT (id_usuario) WHERE salida IS NULL DO NOTHING", nativeQuery = true)
    int abrirSiFalta(@Param("idUsuario") Long idUsuario, @Param("ahora") Instant ahora);

    /** Closes the open period; 0 when there was none (e.g. two clicks at once: only one closes it). */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query(value = "UPDATE jornada SET salida = :ahora WHERE id_usuario = :idUsuario AND salida IS NULL AND entrada < :ahora",
            nativeQuery = true)
    int cerrarAbierta(@Param("idUsuario") Long idUsuario, @Param("ahora") Instant ahora);

    /** Periods that started in [desde, hasta), optionally of one person, newest first. */
    @Query("select j from Jornada j join fetch j.usuario u join fetch u.rol left join fetch j.editadaPor "
            + "where j.entrada >= :desde and j.entrada < :hasta and (:idUsuario is null or u.idUsuario = :idUsuario) "
            + "order by j.entrada desc")
    List<Jornada> findEntre(@Param("desde") Instant desde, @Param("hasta") Instant hasta,
                            @Param("idUsuario") Long idUsuario);

    /**
     * Other periods of the same person that overlap [entrada, salida); an open one counts as never ending,
     * and {@code salida} null means the corrected period is still open.
     */
    @Query("select count(j) from Jornada j where j.usuario.idUsuario = :idUsuario and j.idJornada <> :excluir "
            + "and (j.salida is null or j.salida > :entrada) "
            + "and (cast(:salida as timestamp) is null or j.entrada < :salida)")
    long contarSuperpuestas(@Param("idUsuario") Long idUsuario, @Param("excluir") Long excluir,
                            @Param("entrada") Instant entrada, @Param("salida") Instant salida);

    /** Open periods that began before {@code limite}: someone forgot to clock out. */
    @Query("select j from Jornada j join fetch j.usuario where j.salida is null and j.entrada < :limite order by j.entrada")
    List<Jornada> findAbiertasDesde(@Param("limite") Instant limite);
}
