package shopify.api.core.modulos.orden.modelo;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Lo que figura en el comprobante de pago de una orden: totales, líneas y lo que rebajó el precio. Solo lectura. */
public record ComprobanteOrden(
        UUID ordenId,
        UUID tiendaId,
        String numeroOrden,
        String numeroPedido,
        String nombreCliente,
        String correoCliente,
        String tokenAcceso,
        String codigoCupon,
        String nombreTarifaEnvio,
        BigDecimal subtotal,
        BigDecimal descuentoTotal,
        BigDecimal costoEnvio,
        BigDecimal impuestosTotal,
        BigDecimal total,
        boolean preciosIncluyenImpuesto,
        Instant fechaCreacion,
        List<Linea> lineas) {

    /** {@code precioLista} y {@code campana} solo vienen si una campaña rebajó el precio de esa línea. */
    public record Linea(String producto, String variante, int cantidad, BigDecimal precioUnitario, BigDecimal totalLinea,
                        BigDecimal precioLista, String campana) {
    }
}
