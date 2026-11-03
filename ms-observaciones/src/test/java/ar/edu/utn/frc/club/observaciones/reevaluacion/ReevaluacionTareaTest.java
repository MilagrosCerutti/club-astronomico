package ar.edu.utn.frc.club.observaciones.reevaluacion;

import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Que el cron de reevaluacion.cron quede registrado lo prueban ArranqueTest y PerfilDemoTest. */
@ExtendWith(MockitoExtension.class)
class ReevaluacionTareaTest {

    @Mock
    private ReevaluacionService servicio;

    @InjectMocks
    private ReevaluacionTarea tarea;

    @Test
    void ejecutarHaceUnaPasada() {
        tarea.ejecutar();

        verify(servicio).ejecutar();
    }
}
