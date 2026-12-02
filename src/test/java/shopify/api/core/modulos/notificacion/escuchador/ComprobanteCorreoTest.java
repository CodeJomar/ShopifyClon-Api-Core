package shopify.api.core.modulos.notificacion.escuchador;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import shopify.api.core.modulos.notificacion.plantilla.DatosComprobante;
import shopify.api.core.modulos.notificacion.plantilla.Plantillas;
import shopify.api.core.modulos.notificacion.plantilla.Plantillas.Mensaje;
import shopify.api.core.modulos.orden.modelo.ComprobanteOrden;
import shopify.api.core.modulos.orden.modelo.ComprobanteOrden.Linea;
import shopify.api.core.modulos.orden.modelo.PasarelaPago;
import shopify.api.core.modulos.pago.servicio.PagoComprobanteServicio.ResumenPago;
import shopify.api.core.modulos.tienda.modelo.DatosContactoTienda;

/** R-032: el comprobante de pago completo que se envía por correo. */
class ComprobanteCorreoTest {

    private static final Instant PAGO = Instant.parse("2026-11-25T15:30:00Z"); // 10:30 en Lima

    private static DatosContactoTienda tienda() {
        return new DatosContactoTienda(UUID.randomUUID(), "Café Andino", "cafe-andino", "PEN", "contacto@cafe.test", "duenio@cafe.test",
                "America/Lima");
    }

    private static ComprobanteOrden orden(String cupon, String campana, BigDecimal descuento) {
        List<Linea> lineas = List.of(
                new Linea("Café Cusco Selecto 250 g", "Grano", 2, new BigDecimal("28.80"), new BigDecimal("57.60"),
                        campana == null ? null : new BigDecimal("32.00"), campana),
                new Linea("Taza de Cerámica", "Por defecto", 1, new BigDecimal("38.00"), new BigDecimal("38.00"), null, null));
        return new ComprobanteOrden(UUID.randomUUID(), UUID.randomUUID(), "#1001", "P-2026-0007", "Ana <Pérez>", "ana@prueba.test", "tok123",
                cupon, "Estándar", new BigDecimal("95.60"), descuento, new BigDecimal("8.00"), new BigDecimal("16.20"),
                new BigDecimal("103.60").subtract(descuento), true, Instant.parse("2026-11-25T15:00:00Z"), lineas);
    }

    @Test
    void elComprobanteTrae_todoLoPedido() {
        var datos = ArmadorComprobante.armar(orden("DIEZ", "BLACK_FRIDAY", new BigDecimal("5.00")), tienda(),
                Optional.of(new ResumenPago(PasarelaPago.STRIPE, PAGO, null, "visa", "4242")), "https://otemu.test/tienda/cafe-andino/orden/tok123");

        assertThat(datos.fechaPago()).isEqualTo("25/11/2026 10:30");
        assertThat(datos.metodoPago()).isEqualTo("Tarjeta Visa terminada en 4242");
        assertThat(datos.campana()).isEqualTo("Black Friday");
        assertThat(datos.ahorroCampana()).isEqualByComparingTo("7.20"); // (32,00 - 28,80) x 2
        assertThat(datos.lineas().get(1).producto()).isEqualTo("Taza de Cerámica"); // «Por defecto» no se muestra
        assertThat(datos.lineas().get(0).producto()).isEqualTo("Café Cusco Selecto 250 g - Grano");

        Mensaje m = Plantillas.comprobante(datos);
        assertThat(m.asunto()).isEqualTo("Pago confirmado de tu orden #1001");
        for (String esperado : List.of("Comprobante de pago", "P-2026-0007", "#1001", "Café Andino", "25/11/2026 10:30",
                "Tarjeta Visa terminada en 4242", "ana@prueba.test", "Café Cusco Selecto 250 g - Grano", "Taza de Cerámica",
                "28.80 PEN", "57.60 PEN", "38.00 PEN", "Precio de lista 32.00 PEN", "Subtotal", "95.60 PEN", "Cupón DIEZ", "-5.00 PEN",
                "Envío (Estándar)", "8.00 PEN", "Impuestos (incluidos en los precios)", "16.20 PEN", "Total pagado", "98.60 PEN",
                "campaña Black Friday", "ahorraste 7.20 PEN", "https://otemu.test/tienda/cafe-andino/orden/tok123")) {
            assertThat(m.html()).as("html: " + esperado).contains(esperado);
        }
        for (String esperado : List.of("#1001", "P-2026-0007", "Tarjeta Visa terminada en 4242", "Café Cusco Selecto 250 g - Grano",
                "x2", "Cupón DIEZ: -5.00 PEN", "Total pagado: 98.60 PEN", "ahorraste 7.20 PEN", "ana@prueba.test")) {
            assertThat(m.texto()).as("texto: " + esperado).contains(esperado);
        }
        assertThat(m.asunto() + m.texto() + m.html()).doesNotContainIgnoringCase("shopify");
    }

    @Test
    void elNombreDelCompradorSeEscapaEnElHtml() {
        var datos = ArmadorComprobante.armar(orden(null, null, BigDecimal.ZERO), tienda(), Optional.empty(), "https://otemu.test/x");

        Mensaje m = Plantillas.comprobante(datos);

        assertThat(m.html()).contains("Ana &lt;Pérez&gt;").doesNotContain("Ana <Pérez>");
        assertThat(m.texto()).contains("Ana <Pérez>");
    }

    @Test
    void sinCuponSinCampanaNiPedidoSoloMuestraLoQueHay() {
        var base = orden(null, null, BigDecimal.ZERO);
        var sinPedido = new ComprobanteOrden(base.ordenId(), base.tiendaId(), base.numeroOrden(), null, base.nombreCliente(),
                base.correoCliente(), base.tokenAcceso(), null, null, base.subtotal(), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("95.60"), false, base.fechaCreacion(), base.lineas());

        Mensaje m = Plantillas.comprobante(ArmadorComprobante.armar(sinPedido, tienda(), Optional.empty(), "https://otemu.test/x"));

        assertThat(m.html()).doesNotContain("Pedido").doesNotContain("Cupón").doesNotContain("campaña").doesNotContain("Impuestos");
        assertThat(m.html()).contains("Envío").contains("Gratis").contains("95.60 PEN").contains("Pago registrado");
    }

    @Test
    void elMetodoDePagoSeDescribeSegunLaPasarela() {
        assertThat(ArmadorComprobante.metodo(Optional.of(new ResumenPago(PasarelaPago.STRIPE, PAGO, null, "mastercard", "5100"))))
                .isEqualTo("Tarjeta Mastercard terminada en 5100");
        assertThat(ArmadorComprobante.metodo(Optional.of(new ResumenPago(PasarelaPago.STRIPE, PAGO, null, null, null)))).isEqualTo("Tarjeta");
        assertThat(ArmadorComprobante.metodo(Optional.of(new ResumenPago(PasarelaPago.MANUAL, PAGO, "DEP-123", null, null))))
                .isEqualTo("Pago manual (ref. DEP-123)");
        assertThat(ArmadorComprobante.metodo(Optional.of(new ResumenPago(PasarelaPago.MANUAL, PAGO, null, null, null)))).isEqualTo("Pago manual");
        assertThat(ArmadorComprobante.metodo(Optional.empty())).isEqualTo("Pago registrado");
    }

    @Test
    void laFechaUsaLaZonaHorariaDeLaTiendaYUnaZonaInvalidaCaeEnLima() {
        var otraZona = new DatosContactoTienda(UUID.randomUUID(), "T", "t", "PEN", "c@t.test", "d@t.test", "Asia/Tokyo");
        var invalida = new DatosContactoTienda(UUID.randomUUID(), "T", "t", "PEN", "c@t.test", "d@t.test", "No/Existe");
        var pago = Optional.of(new ResumenPago(PasarelaPago.MANUAL, PAGO, null, null, null));

        assertThat(ArmadorComprobante.armar(orden(null, null, BigDecimal.ZERO), otraZona, pago, "u").fechaPago()).isEqualTo("26/11/2026 00:30");
        assertThat(ArmadorComprobante.armar(orden(null, null, BigDecimal.ZERO), invalida, pago, "u").fechaPago()).isEqualTo("25/11/2026 10:30");
    }
}
