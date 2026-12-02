package shopify.api.core.modulos.notificacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;

import static org.mockito.Mockito.when;

import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.internet.MimeMessage;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.transaction.support.TransactionTemplate;
import shopify.api.core.modulos.envio.evento.EnvioDespachadoEvento;
import shopify.api.core.modulos.envio.evento.EnvioEntregadoEvento;
import shopify.api.core.modulos.orden.eventos.OrdenCreadaEvento;
import shopify.api.core.modulos.orden.eventos.OrdenPagadaEvento;
import shopify.api.core.modulos.pago.eventos.OrdenCanceladaEvento;
import shopify.api.core.modulos.suscripcion.evento.SuscripcionRenovadaEvento;
import shopify.api.core.modulos.suscripcion.evento.SuscripcionVencidaEvento;
import shopify.api.core.modulos.usuario.evento.CodigoActivacionEmitidoEvento;
import shopify.api.core.modulos.usuario.evento.CodigoRecuperacionEmitidoEvento;
import shopify.api.core.soporte.PruebaIntegracionBase;

/**
 * Notificaciones por correo (T-023). Los eventos se publican dentro de una transacción que confirma, para que los
 * escuchadores salten al commit. El envío es síncrono en pruebas ({@code app.async.sincrono=true}).
 */
@ExtendWith(OutputCaptureExtension.class)
class NotificacionesTest extends PruebaIntegracionBase {

    @Autowired
    private ApplicationEventPublisher publicador;

    @Autowired
    private TransactionTemplate transaccion;

    private UUID tienda;
    private String subdominio;
    private String correoContacto;

    @BeforeEach
    void preparar() {
        reset(correo);
        when(correo.createMimeMessage()).thenAnswer(i -> new JavaMailSenderImpl().createMimeMessage());
        tienda = crearTienda(crearUsuarioActivo(false));
        subdominio = jdbc.queryForObject("SELECT \"Subdominio\" FROM \"Tiendas\" WHERE \"Id\" = ?", String.class, tienda);
        correoContacto = jdbc.queryForObject("SELECT \"CorreoContacto\" FROM \"Tiendas\" WHERE \"Id\" = ?", String.class, tienda);
    }

    // ---- usuario ----

    @Test
    void elCodigoDeActivacionLlegaAlUsuarioConSuVigencia() {
        publicarEnTransaccion(new CodigoActivacionEmitidoEvento("nuevo@prueba.test", "Ana", "482913"));

        Correo correo = unCorreo();
        assertThat(correo.getTo()).containsExactly("nuevo@prueba.test");
        assertThat(correo.getText()).contains("482913").contains("24 horas");
        assertThat(correo.getHtml()).contains("482913").contains("OTemu");
        assertThat(correo.getText()).contains("/activar-cuenta?correo=nuevo%40prueba.test");
        assertThat(correo.getHtml()).contains("/activar-cuenta?correo=nuevo%40prueba.test");
    }

    @Test
    void elCodigoDeRecuperacionLlegaAlUsuarioConSuVigencia() {
        publicarEnTransaccion(new CodigoRecuperacionEmitidoEvento("olvido@prueba.test", "Luis", "551204"));

        Correo correo = unCorreo();
        assertThat(correo.getTo()).containsExactly("olvido@prueba.test");
        assertThat(correo.getText()).contains("551204").contains("30 minutos");
    }

    // ---- orden ----

    @Test
    void unaOrdenCreadaAvisaAlCompradorConEnlaceYALaTienda() {
        UUID orden = ordenDePrueba("#1001", "ab12cd34token");

        publicarEnTransaccion(new OrdenCreadaEvento(tienda, orden, "#1001"));

        List<Correo> correos = correos(2);
        Correo alComprador = correos.stream().filter(m -> m.getTo()[0].equals("comprador@prueba.test")).findFirst().orElseThrow();
        assertThat(alComprador.getText()).contains("#1001").contains("/tienda/" + subdominio + "/orden/ab12cd34token");
        Correo alaTienda = correos.stream().filter(m -> m.getTo()[0].equals(correoContacto)).findFirst().orElseThrow();
        assertThat(alaTienda.getSubject()).contains("Nueva orden #1001");
    }

    @Test
    void unaOrdenPagadaAvisaAlComprador() {
        UUID orden = ordenDePrueba("#1002", "tok-pagada");

        publicarEnTransaccion(new OrdenPagadaEvento(tienda, orden));

        Correo correo = unCorreo();
        assertThat(correo.getTo()).containsExactly("comprador@prueba.test");
        assertThat(correo.getSubject()).contains("Pago confirmado").contains("#1002");
    }

    @Test
    void elCorreoDePagoConfirmadoTraeElComprobanteCompleto() {
        UUID orden = ordenDePrueba("#1010", "tok-comprobante");
        jdbc.update("UPDATE \"Ordenes\" SET \"Subtotal\" = 96.00, \"DescuentoTotal\" = 0, \"CostoEnvio\" = 8.00, "
                + "\"ImpuestosTotal\" = 0, \"Total\" = 104.00, \"NombreTarifaEnvio\" = 'Exprés', \"CodigoCupon\" = 'GRACIAS' WHERE \"Id\" = ?", orden);
        UUID variante = jdbc.queryForObject("SELECT \"Id\" FROM \"VariantesProducto\" LIMIT 1", UUID.class);
        // Dos líneas: una con campaña (lista 40, pagada a 32) y otra sin campaña
        jdbc.update("INSERT INTO \"ItemsOrden\" (\"OrdenId\", \"VarianteId\", \"TituloProducto\", \"TituloVariante\", \"Cantidad\", "
                + "\"PrecioUnitario\", \"TotalLinea\", \"PrecioLista\", \"Campana\") VALUES (?, ?, 'Lámpara de mesa', 'Blanca', 2, 32.00, 64.00, 40.00, 'NAVIDAD')",
                orden, variante);
        jdbc.update("INSERT INTO \"ItemsOrden\" (\"OrdenId\", \"VarianteId\", \"TituloProducto\", \"TituloVariante\", \"Cantidad\", "
                + "\"PrecioUnitario\", \"TotalLinea\") VALUES (?, ?, 'Cable USB', 'Por defecto', 1, 32.00, 32.00)", orden, variante);
        jdbc.update("INSERT INTO \"Pagos\" (\"OrdenId\", \"PasarelaPago\", \"TransaccionId\", \"Monto\", \"Moneda\", \"Estado\", \"Tipo\") "
                + "VALUES (?, 'STRIPE', 'pi_test_comprobante', 104.00, 'USD', 'APROBADO', 'CARGO')", orden);

        publicarEnTransaccion(new OrdenPagadaEvento(tienda, orden));

        Correo correo = unCorreo();
        assertThat(correo.getTo()).containsExactly("comprador@prueba.test");
        assertThat(correo.getSubject()).contains("Pago confirmado").contains("#1010");
        for (String esperado : List.of("Comprobante de pago", "#1010", "Lámpara de mesa - Blanca", "Cable USB", "32.00", "64.00", "Precio de lista 40.00",
                "Cupón GRACIAS", "Envío (Exprés)", "8.00", "Total pagado", "104.00", "Tarjeta Visa terminada en 4242", "comprador@prueba.test",
                "campaña Navidad", "ahorraste 16.00", "/orden/tok-comprobante")) {
            assertThat(correo.getHtml()).as("html: " + esperado).contains(esperado);
        }
        assertThat(correo.getText()).contains("Tarjeta Visa terminada en 4242").contains("Total pagado: 104.00");
    }

    @Test
    void elCorreoDePagoConfirmadoNoFallaSinLineasNiPagoRegistrado() {
        UUID orden = ordenDePrueba("#1011", "tok-sin-pago");

        publicarEnTransaccion(new OrdenPagadaEvento(tienda, orden));

        Correo correo = unCorreo();
        assertThat(correo.getSubject()).contains("#1011");
        assertThat(correo.getHtml()).contains("Pago registrado").contains("Total pagado").contains("25.00");
    }

    @Test
    void unaOrdenCanceladaAvisaAlCompradorConSuMotivo() {
        UUID orden = ordenDePrueba("#1003", "tok-cancelada");

        publicarEnTransaccion(new OrdenCanceladaEvento(tienda, orden, "CLIENTE"));

        Correo correo = unCorreo();
        assertThat(correo.getTo()).containsExactly("comprador@prueba.test");
        assertThat(correo.getText()).contains("tu solicitud");
    }

    // ---- envío ----

    @Test
    void unEnvioDespachadoAvisaAlCompradorConGuiaYSeguimiento() {
        UUID orden = ordenDePrueba("#1004", "tok-despachada");
        UUID envio = envio(orden, "DHL", "GUIA-998", "https://seguimiento.test/998");

        publicarEnTransaccion(new EnvioDespachadoEvento(tienda, envio, orden));

        Correo correo = unCorreo();
        assertThat(correo.getTo()).containsExactly("comprador@prueba.test");
        assertThat(correo.getText()).contains("DHL").contains("GUIA-998").contains("https://seguimiento.test/998");
    }

    @Test
    void unEnvioEntregadoAvisaAlComprador() {
        UUID orden = ordenDePrueba("#1005", "tok-entregada");
        UUID envio = envio(orden, "DHL", "GUIA-1", null);

        publicarEnTransaccion(new EnvioEntregadoEvento(tienda, envio, orden));

        Correo correo = unCorreo();
        assertThat(correo.getTo()).containsExactly("comprador@prueba.test");
        assertThat(correo.getSubject()).contains("fue entregada").contains("#1005");
    }

    // ---- suscripción ----

    @Test
    void unaSuscripcionVencidaAvisaAlPropietario() {
        publicarEnTransaccion(new SuscripcionVencidaEvento(tienda));

        Correo correo = unCorreo();
        assertThat(correo.getTo()).containsExactly(correoDelPropietario());
        assertThat(correo.getSubject()).contains("venció");
    }

    @Test
    void unaSuscripcionRenovadaAvisaAlPropietario() {
        publicarEnTransaccion(new SuscripcionRenovadaEvento(tienda));

        Correo correo = unCorreo();
        assertThat(correo.getTo()).containsExactly(correoDelPropietario());
        assertThat(correo.getSubject()).contains("se renovó");
    }

    // ---- criterios transversales ----

    @Test
    void unEventoDeUnaTransaccionQueHaceRollbackNoEnviaCorreo() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () ->
                transaccion.executeWithoutResult(estado -> {
                    publicador.publishEvent(new CodigoActivacionEmitidoEvento("nuevo@prueba.test", "Ana", "111222"));
                    throw new IllegalStateException("la operación falla después de publicar");
                }));

        verify(correo, never()).send(any(MimeMessage.class));
    }

    @Test
    void unFalloDelCorreoNoRompeLaOperacionQueLoPublicoYSeRegistraUnaAdvertencia(CapturedOutput salida) {
        doThrow(new MailSendException("servidor de correo caído")).when(correo).send(any(MimeMessage.class));

        assertThatCode(() -> transaccion.executeWithoutResult(
                estado -> publicador.publishEvent(new CodigoActivacionEmitidoEvento("nuevo@prueba.test", "Ana", "333444"))))
                .doesNotThrowAnyException();
        verify(correo, times(1)).send(any(MimeMessage.class));
        assertThat(salida.getAll()).contains("No se pudo enviar el correo de activación");
    }

    @Test
    void elCodigoNuncaApareceEnLosLogs(CapturedOutput salida) {
        publicarEnTransaccion(new CodigoActivacionEmitidoEvento("nuevo@prueba.test", "Ana", "909090"));
        publicarEnTransaccion(new CodigoRecuperacionEmitidoEvento("olvido@prueba.test", "Luis", "808080"));

        assertThat(salida.getAll()).doesNotContain("909090").doesNotContain("808080");
    }

    // ---- ayudas ----

    /** Correo ya armado, leído desde el mensaje MIME que recibió el servidor: asunto, destinatario y las dos versiones. */
    record Correo(String[] getTo, String getSubject, String getText, String getHtml) {
        @Override
        public String[] getTo() {
            return getTo;
        }

        static Correo de(MimeMessage mime) {
            try {
                String[] para = {mime.getAllRecipients()[0].toString()};
                mime.saveChanges();
                String[] partes = {"", ""};
                recoger(mime, partes);
                return new Correo(para, mime.getSubject(), partes[0], partes[1]);
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        }

        private static void recoger(Part parte, String[] salida) throws Exception {
            Object contenido = parte.getContent();
            if (contenido instanceof Multipart multi) {
                for (int i = 0; i < multi.getCount(); i++) {
                    BodyPart hija = multi.getBodyPart(i);
                    recoger(hija, salida);
                }
            } else if (parte.isMimeType("text/html")) {
                salida[1] += contenido;
            } else if (parte.isMimeType("text/plain")) {
                salida[0] += contenido;
            }
        }
    }

    private void publicarEnTransaccion(Object evento) {
        transaccion.executeWithoutResult(estado -> publicador.publishEvent(evento));
    }

    private Correo unCorreo() {
        return correos(1).get(0);
    }

    private List<Correo> correos(int esperados) {
        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(correo, times(esperados)).send(captor.capture());
        return captor.getAllValues().stream().map(Correo::de).toList();
    }

    private String correoDelPropietario() {
        return jdbc.queryForObject("SELECT u.\"CorreoElectronico\" FROM \"Usuarios\" u JOIN \"Tiendas\" t "
                + "ON t.\"PropietarioId\" = u.\"Id\" WHERE t.\"Id\" = ?", String.class, tienda);
    }

    /** Orden mínima con comprador conocido y token; el resto de columnas toman sus valores por defecto. */
    private UUID ordenDePrueba(String numero, String token) {
        return jdbc.queryForObject("INSERT INTO \"Ordenes\" (\"TiendaId\", \"NumeroOrden\", \"CorreoCliente\", \"NombreCliente\", "
                + "\"Subtotal\", \"Total\", \"TokenAcceso\") VALUES (?, ?, 'comprador@prueba.test', 'Comprador', 25.00, 25.00, ?) "
                + "RETURNING \"Id\"", UUID.class, tienda, numero, token);
    }

    private UUID envio(UUID orden, String transportista, String guia, String url) {
        return jdbc.queryForObject("INSERT INTO \"Envios\" (\"OrdenId\", \"EmpresaTransporte\", \"NumeroGuia\", "
                + "\"UrlSeguimiento\", \"Estado\") VALUES (?, ?, ?, ?, 'EN_TRANSITO') RETURNING \"Id\"", UUID.class,
                orden, transportista, guia, url);
    }
}
