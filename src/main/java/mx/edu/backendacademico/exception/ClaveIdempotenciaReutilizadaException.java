package mx.edu.backendacademico.exception;

public class ClaveIdempotenciaReutilizadaException extends RuntimeException {
    public ClaveIdempotenciaReutilizadaException() {
        super("La clave de idempotencia ya se utilizó con otro contenido");
    }
}
