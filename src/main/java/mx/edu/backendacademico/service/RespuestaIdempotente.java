package mx.edu.backendacademico.service;

import mx.edu.backendacademico.dto.AlumnoResponse;

public record RespuestaIdempotente(int status, AlumnoResponse body, String location) { }
