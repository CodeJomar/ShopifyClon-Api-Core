package shopify.api.core.modulos.notificacion.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

/** {@code correo} es opcional: sin él se reenvía al correo con que compró el cliente. */
public record ReenviarComprobanteRequest(
        @Email(message = "El formato de correo no es válido")
        @Size(max = 255, message = "El correo no puede superar los 255 caracteres")
        String correo) {
}
