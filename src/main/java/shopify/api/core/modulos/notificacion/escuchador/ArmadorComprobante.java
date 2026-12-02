package shopify.api.core.modulos.notificacion.escuchador;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import shopify.api.core.comun.campana.Campana;
import shopify.api.core.comun.util.Dinero;
import shopify.api.core.modulos.notificacion.plantilla.DatosComprobante;
import shopify.api.core.modulos.orden.modelo.ComprobanteOrden;
import shopify.api.core.modulos.pago.servicio.PagoComprobanteServicio.ResumenPago;
import shopify.api.core.modulos.tienda.modelo.DatosContactoTienda;

/** Convierte lo que guarda el sistema (orden, tienda y pago) en los datos del comprobante que se envía por correo. */
public final class ArmadorComprobante {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.ROOT);

    private ArmadorComprobante() {
    }

    public static DatosComprobante armar(ComprobanteOrden orden, DatosContactoTienda tienda, Optional<ResumenPago> pago, String enlace) {
        var lineas = orden.lineas().stream().map(l -> new DatosComprobante.Linea(descripcion(l.producto(), l.variante()), l.cantidad(),
                l.precioUnitario(), l.precioLista(), l.totalLinea())).toList();

        // Lo que ahorró la campaña: la diferencia entre el precio de lista y el pagado en las líneas rebajadas
        BigDecimal ahorro = Dinero.CERO;
        String campana = null;
        for (var l : orden.lineas()) {
            if (l.campana() != null && l.precioLista() != null) {
                ahorro = ahorro.add(Dinero.multiplicar(l.precioLista().subtract(l.precioUnitario()), l.cantidad()));
                campana = Campana.de(l.campana()).map(Campana::nombre).orElse(l.campana());
            }
        }
        Instant fecha = pago.map(ResumenPago::fecha).filter(f -> f != null).orElse(orden.fechaCreacion());
        return new DatosComprobante(tienda.nombre(), tienda.moneda(), orden.numeroPedido(), orden.numeroOrden(), formatear(fecha, tienda),
                metodo(pago), orden.nombreCliente(), orden.correoCliente(), lineas, orden.codigoCupon(), orden.descuentoTotal(),
                campana, ahorro, orden.subtotal(), orden.nombreTarifaEnvio(), orden.costoEnvio(), orden.impuestosTotal(),
                orden.preciosIncluyenImpuesto(), orden.total(), enlace);
    }

    /** «Camiseta - Negro / M»; la variante «Por defecto» no se muestra. */
    static String descripcion(String producto, String variante) {
        boolean sinOpcion = variante == null || variante.isBlank() || List.of("por defecto", "predeterminada")
                .contains(variante.strip().toLowerCase(Locale.ROOT));
        return sinOpcion ? producto : producto + " - " + variante;
    }

    static String metodo(Optional<ResumenPago> pago) {
        if (pago.isEmpty()) {
            return "Pago registrado";
        }
        ResumenPago p = pago.get();
        return switch (p.pasarela()) {
            case STRIPE -> p.ultimos4() == null ? "Tarjeta"
                    : "Tarjeta " + (p.marca() == null ? "" : mayuscula(p.marca()) + " ") + "terminada en " + p.ultimos4();
            case MANUAL -> p.referencia() == null || p.referencia().isBlank() ? "Pago manual" : "Pago manual (ref. " + p.referencia() + ")";
            default -> p.pasarela().name();
        };
    }

    private static String formatear(Instant fecha, DatosContactoTienda tienda) {
        ZoneId zona;
        try {
            zona = ZoneId.of(tienda.zonaHoraria());
        } catch (DateTimeException | NullPointerException ex) {
            zona = ZoneId.of("America/Lima");
        }
        return FECHA.format(fecha.atZone(zona));
    }

    private static String mayuscula(String texto) {
        return texto.isEmpty() ? texto : Character.toUpperCase(texto.charAt(0)) + texto.substring(1);
    }
}
