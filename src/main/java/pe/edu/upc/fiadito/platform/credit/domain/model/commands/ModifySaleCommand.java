package pe.edu.upc.fiadito.platform.credit.domain.model.commands;

import pe.edu.upc.fiadito.platform.credit.domain.model.valueobjects.SaleRequest;

/** PUT /ventas/{id}: aplica los cambios simulados a la venta (ModificarVenta). */
public record ModifySaleCommand(Long businessId, Long saleId, SaleRequest request) {
}
