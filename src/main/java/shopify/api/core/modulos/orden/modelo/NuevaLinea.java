package shopify.api.core.modulos.orden.modelo;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Línea de la orden con sus instantáneas (título, SKU, precio) tomadas al momento del checkout. Con campaña vigente
 * (R-028), {@code precioUnitario} es el precio final, {@code precioLista} el original y {@code campana} su código.
 */
public record NuevaLinea(
        UUID varianteId,
        String tituloProducto,
        String tituloVariante,
        String sku,
        int cantidad,
        BigDecimal precioUnitario,
        BigDecimal totalLinea,
        boolean requiereEnvio,
        BigDecimal precioLista,
        String campana) {

    /** Línea sin campaña: {@code precioLista} y {@code campana} nulos. */
    public NuevaLinea(UUID varianteId, String tituloProducto, String tituloVariante, String sku, int cantidad,
                      BigDecimal precioUnitario, BigDecimal totalLinea, boolean requiereEnvio) {
        this(varianteId, tituloProducto, tituloVariante, sku, cantidad, precioUnitario, totalLinea, requiereEnvio, null, null);
    }
}
