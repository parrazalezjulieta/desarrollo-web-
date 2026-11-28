package mx.edu.backendacademico.repository.jpa;

import java.util.Optional;
import mx.edu.backendacademico.domain.EstatusAlumno;
import mx.edu.backendacademico.dto.AlumnoResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class IdempotenciaAlumnoJdbcRepository {
    private final JdbcTemplate jdbc;

    public IdempotenciaAlumnoJdbcRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void bloquearClave(String clave) {
        jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", resultSet -> {
            if (!resultSet.next()) {
                throw new IllegalStateException("PostgreSQL no devolvió el resultado del bloqueo");
            }
            return null;
        }, clave);
    }

    public Optional<Registro> buscar(String clave) {
        return jdbc.query("""
                        SELECT huella_sha256, respuesta_status, respuesta_id, respuesta_matricula,
                               respuesta_nombre, respuesta_correo, respuesta_estatus, respuesta_location
                        FROM idempotencia_alumno
                        WHERE clave = ?
                        """,
                (resultSet, rowNum) -> new Registro(
                        resultSet.getString("huella_sha256").strip(),
                        resultSet.getInt("respuesta_status"),
                        new AlumnoResponse(
                                resultSet.getLong("respuesta_id"),
                                resultSet.getString("respuesta_matricula"),
                                resultSet.getString("respuesta_nombre"),
                                resultSet.getString("respuesta_correo"),
                                EstatusAlumno.valueOf(resultSet.getString("respuesta_estatus"))),
                        resultSet.getString("respuesta_location")),
                clave).stream().findFirst();
    }

    public void guardar(String clave, String huella, Long alumnoId, int status,
                        AlumnoResponse body, String location) {
        jdbc.update("""
                        INSERT INTO idempotencia_alumno
                            (clave, huella_sha256, alumno_id, respuesta_status, respuesta_id,
                             respuesta_matricula, respuesta_nombre, respuesta_correo, respuesta_estatus,
                             respuesta_location)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                clave, huella, alumnoId, status, body.id(), body.matricula(), body.nombre(), body.correo(),
                body.estatus().name(), location);
    }

    public record Registro(String huella, int status, AlumnoResponse body, String location) { }
}
