package pe.edu.upc.fiadito.platform.credit.domain.model.commands;

import pe.edu.upc.fiadito.platform.credit.domain.model.valueobjects.SaleRequest;

/** POST /ventas/{id}/simulacion: cómo quedaría la venta con los cambios, sin guardar. */
public record SimulateSaleChangeCommand(Long businessId, Long saleId, SaleRequest request) {
}
