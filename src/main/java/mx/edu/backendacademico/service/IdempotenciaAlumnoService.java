package mx.edu.backendacademico.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import mx.edu.backendacademico.domain.Alumno;
import mx.edu.backendacademico.domain.EstatusAlumno;
import mx.edu.backendacademico.dto.AlumnoMapper;
import mx.edu.backendacademico.dto.AlumnoResponse;
import mx.edu.backendacademico.dto.CrearAlumnoRequest;
import mx.edu.backendacademico.exception.ClaveIdempotenciaInvalidaException;
import mx.edu.backendacademico.exception.ClaveIdempotenciaReutilizadaException;
import mx.edu.backendacademico.repository.jpa.IdempotenciaAlumnoJdbcRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IdempotenciaAlumnoService {
    private static final int MAX_LONGITUD_CLAVE = 255;
    private final AlumnoService alumnos;
    private final IdempotenciaAlumnoJdbcRepository idempotencias;

    public IdempotenciaAlumnoService(AlumnoService alumnos,
                                     IdempotenciaAlumnoJdbcRepository idempotencias) {
        this.alumnos = alumnos;
        this.idempotencias = idempotencias;
    }

    @Transactional
    public RespuestaIdempotente crear(String clave, CrearAlumnoRequest request) {
        if (clave.isBlank() || clave.length() > MAX_LONGITUD_CLAVE) {
            throw new ClaveIdempotenciaInvalidaException();
        }

        var solicitado = new Alumno(null, request.matricula(), request.nombre(),
                request.correo(), EstatusAlumno.ACTIVO);
        String huella = calcularHuella(solicitado);

        idempotencias.bloquearClave(clave);
        var existente = idempotencias.buscar(clave);
        if (existente.isPresent()) {
            var registro = existente.get();
            if (!MessageDigest.isEqual(
                    registro.huella().getBytes(StandardCharsets.US_ASCII),
                    huella.getBytes(StandardCharsets.US_ASCII))) {
                throw new ClaveIdempotenciaReutilizadaException();
            }
            return new RespuestaIdempotente(registro.status(), registro.body(), registro.location());
        }

        Alumno creado = alumnos.crear(request.matricula(), request.nombre(), request.correo());
        AlumnoResponse body = AlumnoMapper.toResponse(creado);
        String location = "/api/v1/alumnos/" + creado.id();
        idempotencias.guardar(clave, huella, creado.id(), 201, body, location);

        return new RespuestaIdempotente(201, body, location);
    }

    private String calcularHuella(Alumno alumno) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update("alumno-v1".getBytes(StandardCharsets.US_ASCII));
            actualizar(digest, alumno.matricula());
            actualizar(digest, alumno.nombre());
            actualizar(digest, alumno.correo());
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 no está disponible", ex);
        }
    }

    private void actualizar(MessageDigest digest, String valor) {
        byte[] bytes = valor.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }
}
