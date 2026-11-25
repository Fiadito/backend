package pe.edu.upc.fiadito.platform.credit.domain.model.valueobjects;

/**
 * Estado guardado de una venta o cuota. EN_MORA se calcula al consultar (fecha vencida y no pagada).
 * GRACIA: cuota del periodo de gracia total (no se paga; su interés se capitaliza).
 */
public enum DebtStatus {
    PENDIENTE, PAGADA, EN_MORA, GRACIA
}
