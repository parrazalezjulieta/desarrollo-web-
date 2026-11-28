package mx.edu.backendacademico.exception;

public class ClaveIdempotenciaInvalidaException extends RuntimeException {
    public ClaveIdempotenciaInvalidaException() {
        super("La clave de idempotencia debe contener entre 1 y 255 caracteres");
    }
}
