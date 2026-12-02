package shopify.api.core.modulos.notificacion.plantilla;

import java.math.BigDecimal;
import java.util.List;

/** Todo lo que lleva el comprobante de pago que se envía por correo (R-032). Los montos van en la moneda de la tienda. */
public record DatosComprobante(
        String tienda,
        String moneda,
        String numeroPedido,
        String numeroOrden,
        String fechaPago,
        String metodoPago,
        String comprador,
        String correoComprador,
        List<Linea> lineas,
        String cupon,
        BigDecimal descuentoCupon,
        String campana,
        BigDecimal ahorroCampana,
        BigDecimal subtotal,
        String tarifaEnvio,
        BigDecimal costoEnvio,
        BigDecimal impuestos,
        boolean impuestosIncluidos,
        BigDecimal total,
        String enlace) {

    /** {@code precioLista} solo viene si una campaña rebajó el precio de esa línea. */
    public record Linea(String producto, int cantidad, BigDecimal precioUnitario, BigDecimal precioLista, BigDecimal importe) {
    }
}
