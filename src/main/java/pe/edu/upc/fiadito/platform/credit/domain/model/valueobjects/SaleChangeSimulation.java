package pe.edu.upc.fiadito.platform.credit.domain.model.valueobjects;

import java.util.List;
import java.util.Set;

/**
 * Resultado de simular un cambio en una venta ya registrada (POST /ventas/{id}/simulacion).
 *
 * @param plan        nueva venta simulada: monto, tasa, cuota, interés, total y plan completo (cuotas pagadas incluidas)
 * @param fullRebuild true si todavía no hay pagos: se rehace todo el plan (producto, cantidad, fecha, modalidad, gracia...);
 *                    false si ya hay cuotas pagadas: solo cambian la tasa y el número de cuotas pendientes
 * @param keptNumbers números de cuota que no cambian (pagadas o de gracia ya transcurrida cuando hay pagos)
 */
public record SaleChangeSimulation(SaleSimulation plan, boolean fullRebuild, Set<Integer> keptNumbers) {

    public List<String> errors() {
        return plan.errors();
    }

    public boolean isValid() {
        return plan.isValid();
    }
}
