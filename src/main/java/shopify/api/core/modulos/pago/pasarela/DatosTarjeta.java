package shopify.api.core.modulos.pago.pasarela;

/** Marca y últimos cuatro dígitos de la tarjeta con que se pagó (nunca el número ni datos sensibles). */
public record DatosTarjeta(String marca, String ultimos4) {
}
