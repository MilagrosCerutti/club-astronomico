package ar.edu.utn.frc.club.observaciones.reevaluacion;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Acá y no en la clase principal: así los @WebMvcTest y @DataJpaTest no activan las tareas (decisión 0017, punto 12). */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class ReevaluacionConfig {
}
