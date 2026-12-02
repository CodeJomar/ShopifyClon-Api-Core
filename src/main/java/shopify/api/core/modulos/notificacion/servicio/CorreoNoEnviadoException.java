package shopify.api.core.modulos.notificacion.servicio;

import org.springframework.http.HttpStatus;
import shopify.api.core.comun.excepcion.ExcepcionNegocio;

/** COM-002: el proveedor de correo no aceptó el mensaje; se puede reintentar. */
public class CorreoNoEnviadoException extends ExcepcionNegocio {

    public CorreoNoEnviadoException() {
        super("COM-002", HttpStatus.BAD_GATEWAY, "No pudimos enviar el correo. Intenta de nuevo en unos minutos", null);
    }
}
