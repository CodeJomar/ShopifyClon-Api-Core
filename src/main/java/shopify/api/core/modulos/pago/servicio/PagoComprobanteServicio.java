package shopify.api.core.modulos.pago.servicio;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import shopify.api.core.modulos.orden.modelo.PasarelaPago;
import shopify.api.core.modulos.pago.entidad.PagoEntidad;
import shopify.api.core.modulos.pago.modelo.EstadoRegistroPago;
import shopify.api.core.modulos.pago.modelo.TipoPago;
import shopify.api.core.modulos.pago.pasarela.DatosTarjeta;
import shopify.api.core.modulos.pago.pasarela.PasarelaEnLinea;
import shopify.api.core.modulos.pago.repositorio.PagoRepositorio;

/**
 * Cómo y cuándo se pagó una orden, para el comprobante (R-032). Solo lectura. La tarjeta (marca y últimos cuatro
 * dígitos) se consulta a la pasarela en el momento y nunca se guarda (PAG-009); no se abre una transacción de base de
 * datos alrededor de la llamada (PAG-010).
 */
@Service
@RequiredArgsConstructor
public class PagoComprobanteServicio {

    private final PagoRepositorio pagos;
    private final PasarelaEnLinea pasarela;

    /** Pago aprobado de la orden. {@code marca} y {@code ultimos4} vienen solo con tarjeta y si la pasarela responde. */
    public record ResumenPago(PasarelaPago pasarela, Instant fecha, String referencia, String marca, String ultimos4) {
    }

    public Optional<ResumenPago> resumenAprobado(UUID ordenId) {
        Optional<PagoEntidad> aprobado = pagos.findByOrdenIdAndEliminadoFalseOrderByFechaCreacionAsc(ordenId).stream()
                .filter(p -> p.getEstado() == EstadoRegistroPago.APROBADO && p.getTipo() == TipoPago.CARGO)
                .findFirst();
        return aprobado.map(pago -> {
            Optional<DatosTarjeta> tarjeta = pago.getPasarelaPago() == PasarelaPago.STRIPE
                    ? pasarela.datosTarjeta(pago.getTransaccionId()) : Optional.empty();
            Instant fecha = pago.getFechaEdicion() != null ? pago.getFechaEdicion() : pago.getFechaCreacion();
            return new ResumenPago(pago.getPasarelaPago(), fecha, pago.getReferencia(),
                    tarjeta.map(DatosTarjeta::marca).orElse(null), tarjeta.map(DatosTarjeta::ultimos4).orElse(null));
        });
    }
}
