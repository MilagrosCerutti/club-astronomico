package ar.edu.utn.frc.club.socios;

/**
 * Para los tests de parámetros: cuando la aplicación no arranca, la excepción que importa (por ejemplo, la
 * BindValidationException de una clave inválida) viene envuelta en otras. La usan los tests de CupoProperties,
 * InasistenciasProperties y SuspensionProperties.
 */
public final class CausasDeArranque {

    private CausasDeArranque() {
    }

    /** Recorre la cadena de causas (getCause) hasta encontrar una del tipo pedido. */
    public static <T extends Throwable> T buscar(Throwable falla, Class<T> tipo) {
        for (Throwable actual = falla; actual != null; actual = actual.getCause()) {
            if (tipo.isInstance(actual)) {
                return tipo.cast(actual);
            }
        }
        throw new AssertionError("La falla no tiene un " + tipo.getSimpleName() + " entre sus causas", falla);
    }
}
