CREATE TABLE idempotencia_alumno (
    clave VARCHAR(255) PRIMARY KEY,
    huella_sha256 CHAR(64) NOT NULL,
    alumno_id BIGINT,
    respuesta_status SMALLINT NOT NULL CHECK (respuesta_status = 201),
    respuesta_id BIGINT NOT NULL,
    respuesta_matricula VARCHAR(30) NOT NULL,
    respuesta_nombre VARCHAR(120) NOT NULL,
    respuesta_correo VARCHAR(160) NOT NULL,
    respuesta_estatus VARCHAR(20) NOT NULL CHECK (respuesta_estatus IN ('ACTIVO', 'BAJA')),
    respuesta_location TEXT NOT NULL,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_idempotencia_huella_sha256
        CHECK (huella_sha256 ~ '^[0-9a-f]{64}$'),
    CONSTRAINT fk_idempotencia_alumno_alumno
        FOREIGN KEY (alumno_id) REFERENCES alumnos(id) ON DELETE SET NULL
);

CREATE INDEX ix_idempotencia_alumno_alumno ON idempotencia_alumno(alumno_id);
