-- ==============================================================================
-- V15: la línea de la orden recuerda el precio de lista y la campaña que la rebajó (R-032)
--   * Sirve para que el comprobante de pago muestre cuánto se ahorró por campaña. Nulos si no hubo campaña.
-- ==============================================================================

ALTER TABLE "ItemsOrden" ADD COLUMN "PrecioLista" DECIMAL(12, 2);
ALTER TABLE "ItemsOrden" ADD COLUMN "Campana" VARCHAR(30);
