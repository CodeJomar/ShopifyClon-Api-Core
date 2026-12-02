package shopify.api.core.modulos.notificacion.servicio;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import shopify.api.core.comun.auditoria.AccionAuditoria;
import shopify.api.core.comun.auditoria.AuditoriaServicio;
import shopify.api.core.comun.excepcion.ConflictoEstadoException;
import shopify.api.core.comun.excepcion.RecursoNoEncontradoException;
import shopify.api.core.modulos.notificacion.correo.EnviadorCorreo;
import shopify.api.core.modulos.notificacion.escuchador.ArmadorComprobante;
import shopify.api.core.modulos.notificacion.plantilla.Plantillas;
import shopify.api.core.modulos.notificacion.plantilla.Plantillas.Mensaje;
import shopify.api.core.modulos.orden.modelo.ComprobanteOrden;
import shopify.api.core.modulos.orden.servicio.OrdenDatosServicio;
import shopify.api.core.modulos.pago.servicio.PagoComprobanteServicio;
import shopify.api.core.modulos.pago.servicio.PagoComprobanteServicio.ResumenPago;
import shopify.api.core.modulos.tienda.servicio.TiendaContactoServicio;

/**
 * Comprobante de pago por correo (R-032): lo arma para el correo automático de pago confirmado y lo reenvía a pedido de
 * la tienda, al comprador o a otra dirección. Solo se emite para una orden con pago aprobado.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ComprobanteServicio {

    private final OrdenDatosServicio ordenes;
    private final TiendaContactoServicio tiendas;
    private final PagoComprobanteServicio pagos;
    private final EnviadorCorreo correo;
    private final AuditoriaServicio auditoria;
    private final TransactionTemplate transaccion;

    @Value("${app.web.url-base:http://localhost:3000}")
    private String urlBase;

    /** Mensaje listo y a quién iba dirigido por defecto (el comprador). */
    public record Armado(String destinatario, Mensaje mensaje) {
    }

    /** {@code correo} va enmascarado («r***@gmail.com»): la respuesta no repite la dirección completa. */
    public record Resultado(boolean enviado, String correo) {
    }

    /** Arma el comprobante de una orden. COM-001 si la orden aún no tiene un pago aprobado. */
    public Armado armar(UUID ordenId) {
        ComprobanteOrden orden = ordenes.comprobante(ordenId);
        Optional<ResumenPago> pago = pagos.resumenAprobado(ordenId);
        if (pago.isEmpty()) {
            throw new ConflictoEstadoException("COM-001", "La orden aún no tiene un pago confirmado: no hay comprobante que enviar");
        }
        var tienda = tiendas.contacto(orden.tiendaId());
        String enlace = urlBase + "/tienda/" + tienda.subdominio() + "/orden/" + orden.tokenAcceso();
        return new Armado(orden.correoCliente(), Plantillas.comprobante(ArmadorComprobante.armar(orden, tienda, pago, enlace)));
    }

    /**
     * Reenvía el comprobante de una orden de la tienda. {@code destino} nulo o vacío usa el correo del comprador.
     * ORD-404 si la orden no es de esa tienda, COM-001 si no está pagada, COM-002 si el proveedor de correo falla.
     */
    public Resultado reenviar(UUID tiendaId, UUID ordenId, String destino) {
        ComprobanteOrden orden = ordenes.comprobante(ordenId);
        if (!orden.tiendaId().equals(tiendaId)) {
            throw new RecursoNoEncontradoException("ORD-404", "No encontramos esa orden");
        }
        Armado armado = armar(ordenId);
        String para = destino == null || destino.isBlank() ? armado.destinatario() : destino.strip().toLowerCase(Locale.ROOT);
        try {
            correo.enviar(para, armado.mensaje().asunto(), armado.mensaje().texto(), armado.mensaje().html());
        } catch (RuntimeException ex) {
            log.warn("No se pudo reenviar el comprobante de la orden {}: {}", orden.numeroOrden(), ex.getClass().getSimpleName());
            throw new CorreoNoEnviadoException();
        }
        String enmascarado = enmascarar(para);
        transaccion.executeWithoutResult(estado -> auditoria.registrar(tiendaId, AccionAuditoria.ORDEN_COMPROBANTE_REENVIADO,
                "Ordenes", ordenId, null, java.util.Map.of("orden", orden.numeroOrden(), "destino", enmascarado)));
        return new Resultado(true, enmascarado);
    }

    /** «rakycarbajal@gmail.com» → «r***@gmail.com». */
    static String enmascarar(String correo) {
        int arroba = correo.indexOf('@');
        return arroba <= 0 ? "***" : correo.charAt(0) + "***" + correo.substring(arroba);
    }
}
