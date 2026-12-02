package shopify.api.core.modulos.notificacion.controlador;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import shopify.api.core.comun.dto.RespuestaApi;
import shopify.api.core.comun.seguridad.ContextoTienda;
import shopify.api.core.comun.seguridad.LimitarPeticiones;
import shopify.api.core.comun.seguridad.PermitidoSinSuscripcion;
import shopify.api.core.comun.seguridad.Permiso;
import shopify.api.core.comun.seguridad.RequierePermiso;
import shopify.api.core.modulos.notificacion.dto.ReenviarComprobanteRequest;
import shopify.api.core.modulos.notificacion.servicio.ComprobanteServicio;
import shopify.api.core.modulos.notificacion.servicio.ComprobanteServicio.Resultado;

@Tag(name = "Panel: comprobantes", description = "Reenvío del comprobante de pago por correo (requiere X-Tienda-Id)")
@RestController
@RequestMapping("/panel/ordenes/{ordenId}/comprobante")
@RequiredArgsConstructor
public class ComprobantePanelControlador {

    private final ComprobanteServicio comprobantes;

    @Operation(summary = "Reenviar el comprobante de pago por correo (al comprador o a otra dirección). Solo órdenes pagadas")
    @PostMapping("/reenviar")
    @RequierePermiso(Permiso.ORDENES_GESTIONAR)
    @PermitidoSinSuscripcion
    @LimitarPeticiones(porMinuto = 5)
    public ResponseEntity<RespuestaApi<Resultado>> reenviar(
            ContextoTienda contexto, @PathVariable UUID ordenId,
            @Valid @RequestBody(required = false) ReenviarComprobanteRequest solicitud) {
        String destino = solicitud == null ? null : solicitud.correo();
        return RespuestaApi.ok(comprobantes.reenviar(contexto.tiendaId(), ordenId, destino), "Comprobante enviado");
    }
}
